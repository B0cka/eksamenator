package com.B0cka.ege.controller;

import com.B0cka.ege.aspect.TrackEventAspect;
import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.component.mapper.TaskDtoMapper;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.EntitlementRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.flow.FlowPolicy;
import com.B0cka.ege.service.impl.TaskServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.dynamic.loading.ClassReloadingStrategy;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

import static net.bytebuddy.matcher.ElementMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Opt-in, single-client diagnostic benchmark. No timers or bytecode changes enter production. */
public final class FlowPerformanceProbe {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static HikariDataSource pool;
    private static boolean instrumented;

    public static DataSource pooled(String url, String user, String password) {
        HikariConfig settings = new HikariConfig();
        settings.setJdbcUrl(url);
        settings.setUsername(user);
        settings.setPassword(password);
        settings.setMaximumPoolSize(4);
        settings.setMinimumIdle(4);
        settings.setPoolName("flow-performance-test");
        pool = new HikariDataSource(settings);
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    Object result = invoke(pool, method, args);
                    return result instanceof Connection connection ? connection(connection) : result;
                });
    }

    public static void close() {
        if (instrumented) {
            try { ClassReloadingStrategy.fromInstalledAgent().reset(TaskServiceImpl.class, TaskDtoMapper.class); }
            catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
            instrumented = false;
        }
        if (pool != null) pool.close();
        CURRENT.remove();
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
    }

    private static Connection connection(Connection connection) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    Object result = invoke(connection, method, args);
                    if (result instanceof Statement statement) {
                        String sql = args != null && args.length > 0 && args[0] instanceof String text ? text : "";
                        Class<?> type = statement instanceof PreparedStatement ? PreparedStatement.class : Statement.class;
                        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
                            if (!m.getName().startsWith("execute")) return invoke(statement, m, a);
                            String executed = sql.isEmpty() && a != null && a.length > 0 && a[0] instanceof String text ? text : sql;
                            long start = System.nanoTime();
                            try { return invoke(statement, m, a); }
                            finally { record("sql." + sqlKind(executed), System.nanoTime() - start, true); }
                        });
                    }
                    return result;
                });
    }

    private static String sqlKind(String sql) {
        String normalized = sql.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("with scoped_tasks") || normalized.contains("with scoped_types")) return "recent";
        if (normalized.contains("task_images")) return "images";
        if (normalized.contains("ege_tasks")) return "tasks";
        if (normalized.contains("entitlements")) return "entitlement";
        if (normalized.contains("app_events")) return "events";
        if (normalized.contains("solved_tasks")) return normalized.startsWith("insert") ? "issuance" : "history";
        if (normalized.contains("user_roles")) return "roles";
        if (normalized.contains("users")) return "user";
        return "other";
    }

    private static void record(String key, long nanos, boolean sql) {
        Frame frame = CURRENT.get();
        if (frame == null) return;
        String prefix = frame.background ? "background." : "request.";
        frame.sample.nanos.computeIfAbsent(prefix + key, ignored -> new LongAdder()).add(nanos);
        frame.sample.counts.computeIfAbsent(prefix + key, ignored -> new LongAdder()).increment();
        if (sql) frame.sample.counts.computeIfAbsent(prefix + "sql.total", ignored -> new LongAdder()).increment();
    }

    public static long beginMethod(String method) {
        Frame frame = CURRENT.get();
        if (frame == null) return 0;
        long now = System.nanoTime();
        if (method.equals("findTaskIds")) frame.selectionStart = now;
        return now;
    }

    public static void endMethod(String method, long start) {
        Frame frame = CURRENT.get();
        if (frame == null || start == 0) return;
        long now = System.nanoTime();
        record("method." + method, now - start, false);
        if (method.equals("selectRandom") && frame.selectionStart != 0) {
            record("taskSelection", now - frame.selectionStart, false);
            frame.selectionStart = 0;
        }
    }

    public static class MethodAdvice {
        @Advice.OnMethodEnter
        public static long enter(@Advice.Origin("#m") String method) { return beginMethod(method); }
        @Advice.OnMethodExit(onThrowable = Throwable.class)
        public static void exit(@Advice.Origin("#m") String method, @Advice.Enter long start) { endMethod(method, start); }
    }

    private static void instrument() {
        ClassReloadingStrategy strategy = ClassReloadingStrategy.fromInstalledAgent();
        new ByteBuddy().redefine(TaskServiceImpl.class).visit(Advice.to(MethodAdvice.class)
                        .on(named("findTaskIds").or(named("selectRandom")).or(named("filterBySource"))))
                .make().load(TaskServiceImpl.class.getClassLoader(), strategy);
        new ByteBuddy().redefine(TaskDtoMapper.class).visit(Advice.to(MethodAdvice.class)
                        .on(named("fromEntity").and(takesArguments(TaskEntity.class))))
                .make().load(TaskDtoMapper.class.getClassLoader(), strategy);
        instrumented = true;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAsync
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @Import(TrackEventAspect.class)
    public static class Config {
        @Bean
        static BeanPostProcessor performanceTiming() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (!(bean instanceof AnalyticsRepository || bean instanceof TaskRepository
                            || bean instanceof EntitlementRepository || bean instanceof FlowPolicy)) return bean;
                    ProxyFactory proxy = new ProxyFactory(bean);
                    if (bean instanceof FlowPolicy) proxy.setProxyTargetClass(true);
                    proxy.addAdvice((MethodInterceptor) call -> {
                        String method = call.getMethod().getName();
                        String key = null;
                        if (bean instanceof AnalyticsRepository && method.equals("findRecentTypeStats")) key = "recentRepository";
                        if (bean instanceof TaskRepository && method.equals("findAllById")) key = "entityRepository";
                        if (bean instanceof TaskRepository && method.equals("findIdsByGradeAndTaskTypeAndSubject")) key = "idsRepository";
                        if (bean instanceof EntitlementRepository && method.equals("findByUserExternalId")) key = "entitlementRepository";
                        if (bean instanceof FlowPolicy && method.equals("chooseNext")) key = "policy";
                        long start = System.nanoTime();
                        try { return call.proceed(); }
                        finally { if (key != null) record(key, System.nanoTime() - start, false); }
                    });
                    return proxy.getProxy();
                }
            };
        }

        @Bean(name = "taskExecutor")
        ThreadPoolTaskExecutor taskExecutor() {
            ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
            executor.setCorePoolSize(1);
            executor.setMaxPoolSize(1);
            executor.setThreadNamePrefix("flow-perf-bank-");
            executor.setWaitForTasksToCompleteOnShutdown(true);
            executor.setTaskDecorator(task -> {
                Frame parent = CURRENT.get();
                if (parent == null) return task;
                CompletableFuture<Void> done = new CompletableFuture<>();
                parent.sample.work.add(done);
                return () -> {
                    CURRENT.set(new Frame(parent.sample, true));
                    long start = System.nanoTime();
                    try { task.run(); }
                    catch (RuntimeException | Error failure) { done.completeExceptionally(failure); throw failure; }
                    finally { record("asyncWork", System.nanoTime() - start, false); CURRENT.remove(); done.complete(null); }
                };
            });
            return executor;
        }
    }

    private static class Frame {
        final Sample sample;
        final boolean background;
        long selectionStart;
        Frame(Sample sample, boolean background) { this.sample = sample; this.background = background; }
    }

    private static class Sample {
        final Map<String, LongAdder> nanos = new ConcurrentHashMap<>();
        final Map<String, LongAdder> counts = new ConcurrentHashMap<>();
        final List<CompletableFuture<Void>> work = new ArrayList<>();
        double apiMs;
        Map<String, Double> measurements() {
            Map<String, Double> result = new TreeMap<>();
            result.put("api.ms", apiMs);
            nanos.forEach((key, value) -> result.put(key + ".ms", value.doubleValue() / 1_000_000));
            counts.forEach((key, value) -> result.put(key + ".count", value.doubleValue()));
            return result;
        }
    }

    private record Fixture(String name, int perType, int answerCount, int variantCount, int textChars, boolean warmIds) {}

    public static void run(ApplicationContext context, MockMvc mvc, DataSource source, Instant now, String freeUser) throws Exception {
        instrument();
        int warmup = Integer.getInteger("flow.perf.warmup", 12);
        int iterations = Integer.getInteger("flow.perf.iterations", 40);
        assertTrue(warmup >= 5 && iterations >= 20);
        JdbcTemplate jdbc = new JdbcTemplate(source);
        ObjectMapper json = context.getBean(ObjectMapper.class);
        String proUser = UUID.randomUUID().toString();
        context.getBean(UserRepository.class).save(UserEntity.builder().externalId(proUser).username("perf-pro")
                .enabled(true).roles(List.of("ROLE_USER")).build());
        JwtService jwt = context.getBean(JwtService.class);
        Map<String, String> tokens = Map.of("BANK", jwt.generateToken(freeUser, List.of("ROLE_USER")),
                "FLOW_FREE", jwt.generateToken(freeUser, List.of("ROLE_USER")),
                "FLOW_PRO", jwt.generateToken(proUser, List.of("ROLE_USER")));
        List<Map<String, Object>> scenarios = new ArrayList<>();
        Path output = Path.of(System.getProperty("flow.perf.output", "target/flow-performance.json"));
        for (Fixture fixture : List.of(new Fixture("small_warm", 50, 1000, 500, 2048, true),
                new Fixture("small_cold_ids", 50, 1000, 500, 2048, false),
                new Fixture("large_pool", 750, 1000, 500, 8192, true),
                new Fixture("long_history", 50, 40000, 20000, 2048, true))) {
            System.out.println("PERF seeding " + fixture.name());
            seed(jdbc, fixture, freeUser, proUser, now);
            Map<String, Set<Long>> byType = new HashMap<>();
            jdbc.query("SELECT id, task_type FROM ege_tasks", row -> {
                byType.computeIfAbsent(row.getString("task_type"), ignored -> new HashSet<>()).add(row.getLong("id"));
            });
            TaskIdCache cache = context.getBean(TaskIdCache.class);
            reset(cache, context.getBean(UserProgressCache.class));
            if (fixture.warmIds()) {
                when(cache.getIdsByTypeAndGradeAndSubject(anyString(), eq(11L), eq("perf")))
                        .thenAnswer(call -> byType.get(call.getArgument(0)));
            }
            long baseRow = jdbc.queryForObject("SELECT max(id) FROM solved_tasks", Long.class);
            Map<String, List<Map<String, Double>>> raw = new LinkedHashMap<>();
            for (String mode : tokens.keySet()) raw.put(mode, new ArrayList<>());
            // Rotate order on every round to reduce JIT/GC/order bias between BANK and Flow.
            List<String> modes = List.of("BANK", "FLOW_FREE", "FLOW_PRO");
            for (int i = -warmup; i < iterations; i++) {
                for (int offset = 0; offset < modes.size(); offset++) {
                    String mode = modes.get(Math.floorMod(i + offset, modes.size()));
                    Sample sample = request(mvc, json, mode, tokens.get(mode));
                    assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM solved_tasks WHERE id > ?", Long.class, baseRow));
                    if (i >= 0) raw.get(mode).add(sample.measurements());
                    jdbc.update("DELETE FROM solved_tasks WHERE id > ?", baseRow);
                    jdbc.execute("TRUNCATE TABLE app_events");
                }
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("fixture", fixture);
            result.put("taskCount", fixture.perType() * 8);
            result.put("standaloneAnswers", fixture.answerCount() * 6);
            result.put("variantAnswers", fixture.variantCount() * 6);
            result.put("warmupPerMode", warmup);
            result.put("samplesPerMode", iterations);
            result.put("raw", raw);
            Map<String, Object> summary = new LinkedHashMap<>();
            raw.forEach((mode, samples) -> summary.put(mode, summarize(samples)));
            result.put("summary", summary);
            result.put("recentExplain", explain(jdbc, freeUser));
            scenarios.add(result);
            Files.createDirectories(output.toAbsolutePath().getParent());
            json.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                    "java", System.getProperty("java.runtime.version"), "postgres", jdbc.queryForObject("SELECT version()", String.class),
                    "scenarios", scenarios));
            System.out.println("PERF completed " + fixture.name() + ": " + json.writeValueAsString(summary));
        }
        // Additional workload: all long-history answers belong to one type; seven types are unseen.
        jdbc.execute("UPDATE solved_tasks SET task_id=((task_id-1)/8)*8+1");
        jdbc.execute("UPDATE variant_answers SET task_id=((task_id-1)/8)*8+1");
        jdbc.execute("ANALYZE solved_tasks");
        jdbc.execute("ANALYZE variant_answers");
        String query = AnalyticsRepository.class.getMethod("findRecentTypeStats",String.class,Long.class,String.class)
                .getAnnotation(org.springframework.data.jpa.repository.Query.class).value();
        var named = new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc);
        Map<String,Object> params = Map.of("userId",freeUser,"grade",11L,"subject","perf");
        List<Double> sparseTimings = new ArrayList<>();
        for (int i = -5; i < 20; i++) {
            long started = System.nanoTime();
            var actual = named.queryForList(query,params);
            double elapsed = (System.nanoTime()-started)/1_000_000.0;
            assertEquals(8,actual.size());
            for (var row : actual) {
                assertEquals(row.get("taskType").equals("1") ? 8L : 0L, row.get("attemptCount"));
            }
            if (i>=0) sparseTimings.add(elapsed);
        }
        json.writerWithDefaultPrettyPrinter().writeValue(output.resolveSibling("sparse-history-sql.json").toFile(),sparseTimings);
        System.out.println("PERF sparse history: " + sparseTimings);
        System.out.println("PERF results " + output.toAbsolutePath());
    }

    private static Sample request(MockMvc mvc, ObjectMapper json, String mode, String token) throws Exception {
        Sample sample = new Sample();
        CURRENT.set(new Frame(sample, false));
        var request = mode.equals("BANK") ? get("/ege/tasks/1/1/perf") : post("/ege/tasks/flow/next").param("subject", "perf");
        org.springframework.test.web.servlet.MvcResult response;
        long start = System.nanoTime();
        try { response = mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn(); }
        finally { sample.apiMs = (System.nanoTime() - start) / 1_000_000.0; CURRENT.remove(); }
        for (CompletableFuture<Void> work : sample.work) work.get(30, TimeUnit.SECONDS);
        assertEquals(200, response.getResponse().getStatus(), response.getResponse().getContentAsString());
        JsonNode body = json.readTree(response.getResponse().getContentAsByteArray());
        JsonNode task;
        if (mode.equals("BANK")) { assertEquals(1, body.size()); task = body.get(0); }
        else { assertEquals("TASK", body.path("state").asText()); task = body.get("task"); }
        assertEquals(2, task.get("images").size());
        assertFalse(task.get("answer").asText().isBlank());
        return sample;
    }

    private static void seed(JdbcTemplate jdbc, Fixture f, String free, String pro, Instant now) {
        jdbc.execute("TRUNCATE TABLE app_events, solved_tasks, ege_tasks, variants, variant_submissions, variant_answers, entitlements RESTART IDENTITY CASCADE");
        int tasks = f.perType() * 8;
        jdbc.update("INSERT INTO ege_tasks (grade,subject,task_type,external_id,question_html,solution_html,answer,source,answer_type) "
                        + "SELECT 11,'perf',((g-1)%8+1)::text,'perf-'||g,repeat(md5(g::text),?),repeat(md5((g+1)::text),?),'1','TEST','SHORT_ANSWER' FROM generate_series(1,?) g",
                f.textChars()/32, f.textChars()/32, tasks);
        jdbc.execute("INSERT INTO task_images(task_id,kind,url,position) SELECT id,'FIGURE','/perf/image-'||id||'-'||n,n FROM ege_tasks CROSS JOIN generate_series(1,2) n");
        String other = UUID.randomUUID().toString();
        for (String user : List.of(free, pro, other)) {
            int factor = user.equals(other) ? 4 : 1;
            jdbc.update("INSERT INTO solved_tasks(user_id,task_id,external_id,myself,correct,solved_at,mode) SELECT ?,((g-1)%?)+1,'perf-'||(((g-1)%?)+1),true,g%5<>0,?::timestamp-interval '1 day'-g*interval '1 second','BANK' FROM generate_series(1,?) g",
                    user,tasks,tasks,LocalDateTime.ofInstant(now,ZoneOffset.UTC),f.answerCount()*factor);
            long variant = jdbc.queryForObject("INSERT INTO variants(grade,subject) VALUES (11,'perf') RETURNING id", Long.class);
            jdbc.update("INSERT INTO variant_submissions(variant_id,user_id,submitted_at) SELECT ?,?,?::timestamp-interval '1 day'-g*interval '1 second' FROM generate_series(1,?) g",
                    variant,user,LocalDateTime.ofInstant(now,ZoneOffset.UTC),f.variantCount()*factor);
            jdbc.update("INSERT INTO variant_answers(submission_id,task_id,external_id,correct) SELECT id,((id-1)%?)+1,'perf-'||(((id-1)%?)+1),id%5<>0 FROM variant_submissions WHERE variant_id=?",tasks,tasks,variant);
        }
        for (String user : List.of(free, pro)) {
            jdbc.update("INSERT INTO solved_tasks(user_id,task_id,external_id,myself,solved_at,mode,recommendation_reason) VALUES (?,1,'perf-1',false,?,'FLOW','NORMAL')",
                    user,LocalDateTime.ofInstant(now.minusSeconds(60),ZoneOffset.UTC));
        }
        jdbc.update("INSERT INTO entitlements(user_external_id,plan_code,expires_at,source_payment_id) VALUES (?,'TEST_PRO',?,?)",
                pro,java.sql.Timestamp.from(now.plusSeconds(86400)),UUID.randomUUID());
        for (String table : List.of("ege_tasks","task_images","solved_tasks","variants","variant_submissions","variant_answers","entitlements","users","user_roles","app_events")) {
            jdbc.execute("ANALYZE " + table);
        }
    }

    private static Map<String, Object> summarize(List<Map<String, Double>> samples) {
        Set<String> keys = new java.util.TreeSet<>();
        samples.forEach(sample -> keys.addAll(sample.keySet()));
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : keys) {
            double[] values = samples.stream().mapToDouble(sample -> sample.getOrDefault(key,0.0)).sorted().toArray();
            result.put(key, Map.of("p50", values[(int)Math.ceil(values.length*0.5)-1], "p95", values[(int)Math.ceil(values.length*0.95)-1]));
        }
        return result;
    }

    private static String explain(JdbcTemplate jdbc, String user) throws Exception {
        Method method = AnalyticsRepository.class.getMethod("findRecentTypeStats",String.class,Long.class,String.class);
        String sql = method.getAnnotation(org.springframework.data.jpa.repository.Query.class).value()
                .replace(":userId", "'"+user+"'").replace(":grade","11").replace(":subject","'perf'");
        return jdbc.queryForObject("EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) "+sql, String.class);
    }
}