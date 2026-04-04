package com.B0cka.ege.aspect;

import com.B0cka.ege.entity.AppEventEntity;
import com.B0cka.ege.repository.AppEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.LocalDateTime;

@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class TrackEventAspect {

    private final AppEventRepository appEventRepository;

    @AfterReturning("@annotation(trackEvent)")
    public void afterReturning(JoinPoint joinPoint, TrackEvent trackEvent) {
        String userId = extractUserId();

        Long grade = resolveLongValue(joinPoint, trackEvent.gradeParam());
        String subject = resolveStringValue(joinPoint, trackEvent.subjectParam());

        AppEventEntity event = AppEventEntity.builder()
                .eventType(trackEvent.value().name())
                .userId(userId)
                .grade(grade)
                .subject(subject)
                .createdAt(LocalDateTime.now())
                .build();

        appEventRepository.save(event);

        log.info("Tracked event={}, userId={}, grade={}, subject={}",
                event.getEventType(), event.getUserId(), event.getGrade(), event.getSubject());
    }

    private String extractUserId() {
        try {
            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            if (principal instanceof String s) {
                return s;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Long resolveLongValue(JoinPoint joinPoint, String path) {
        Object value = resolveValue(joinPoint, path);
        if (value instanceof Long l) return l;
        if (value instanceof Integer i) return i.longValue();
        if (value instanceof String s) {
            try {
                return Long.valueOf(s);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String resolveStringValue(JoinPoint joinPoint, String path) {
        Object value = resolveValue(joinPoint, path);
        return value != null ? String.valueOf(value) : null;
    }

    private Object resolveValue(JoinPoint joinPoint, String path) {
        if (path == null || path.isBlank()) return null;

        if (path.contains(".")) {
            String[] parts = path.split("\\.", 2);
            String argName = parts[0];
            String nestedField = parts[1];

            Object targetArg = findArgumentByName(joinPoint, argName);
            if (targetArg == null) return null;

            return invokeGetter(targetArg, nestedField);
        }

        return findArgumentByName(joinPoint, path);
    }

    private Object findArgumentByName(JoinPoint joinPoint, String targetName) {
        try {
            Method method = extractMethod(joinPoint);
            Parameter[] parameters = method.getParameters();
            Object[] args = joinPoint.getArgs();

            for (int i = 0; i < parameters.length; i++) {
                if (parameters[i].getName().equals(targetName)) {
                    return args[i];
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Method extractMethod(JoinPoint joinPoint) {
        String methodName = joinPoint.getSignature().getName();
        Class<?> targetClass = joinPoint.getTarget().getClass();

        for (Method method : targetClass.getMethods()) {
            if (method.getName().equals(methodName)
                    && method.getParameterCount() == joinPoint.getArgs().length) {
                return method;
            }
        }
        throw new IllegalStateException("Method not found for joinPoint: " + methodName);
    }

    private Object invokeGetter(Object target, String fieldName) {
        try {
            String getter = "get" + Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            Method method = target.getClass().getMethod(getter);
            return method.invoke(target);
        } catch (Exception ignored) {
        }

        try {
            String getter = "is" + Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            Method method = target.getClass().getMethod(getter);
            return method.invoke(target);
        } catch (Exception ignored) {
        }

        return null;
    }
}