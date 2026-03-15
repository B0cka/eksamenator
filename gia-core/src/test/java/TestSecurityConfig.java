import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

import java.time.LocalDateTime;

@TestConfiguration
class TestSecurityConfig {

    @Bean
    SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(testAuthenticationEntryPoint())
                )
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }

    @Bean
    AuthenticationEntryPoint testAuthenticationEntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");

            String body = """
                    {
                      "timestamp": "%s",
                      "status": 401,
                      "error": "UNAUTHORIZED",
                      "message": "Требуется авторизация",
                      "path": "%s"
                    }
                    """.formatted(LocalDateTime.now(), request.getRequestURI());

            response.getWriter().write(body);
        };
    }
}