package dev.codelad.lunchservice.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * Конфигурация публичных endpoints (не требующих аутентификации).
 * <p>
 * Единый источник правды для SecurityConfig и JwtAuthenticationFilter.
 * Если endpoint добавлен сюда — он автоматически публичный в обоих местах.
 * <p>
 * Активируется только при spring.security.public-endpoints.enabled=true
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "spring.security.public-endpoints.enabled", havingValue = "true")
public class PublicEndpointsConfig {

    /**
     * Публичные endpoints (без JWT аутентификации).
     */
    public static final Set<String> PUBLIC_ENDPOINTS = Set.of(
            // Health check
            "/actuator/health",
            
            // Swagger / API docs
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/swagger-resources/**",
            "/webjars/**",
            
            // Auth endpoints
            "/api/v1/auth/login",
            "/api/test-auth/**",
            
            // Public lunch endpoints (categories - read-only, venue profiles - read-only by ID, dishes - read-only by category)
            "/api/v1/lunch/categories",
            "/api/v1/lunch/venue/{id}",
            "/api/v1/lunch/dish",
            
            // Public combo booking endpoints (cancel by code, lookup by phone)
            "/api/v1/lunch/combo-booking/cancel-by-code",
            "/api/v1/lunch/combo-booking/cancel-by-code-and-phone",
            "/api/v1/lunch/combo-booking/by-phone"
    );

    /**
     * Проверить, является ли endpoint публичным.
     */
    public static boolean isPublicEndpoint(String uri) {
        // Точное совпадение
        if (PUBLIC_ENDPOINTS.contains(uri)) {
            return true;
        }

        // Совпадение по prefix (для /** patterns)
        for (String pattern : PUBLIC_ENDPOINTS) {
            if (pattern.endsWith("/**")) {
                String basePath = pattern.substring(0, pattern.length() - 3);
                if (uri.startsWith(basePath)) {
                    return true;
                }
            }

            // Совпадение по паттерну с {param} (например /api/v1/lunch/venue/{id})
            if (pattern.contains("{")) {
                // Заменяем {param} на [^/]+ для regex
                String regex = pattern.replaceAll("\\{[^}]+\\}", "[^/]+");
                if (uri.matches(regex)) {
                    // Исключаем специальные path params
                    String paramValue = uri.substring(uri.lastIndexOf("/") + 1);
                    if ("my".equals(paramValue) || "manager".equals(paramValue) || "employee".equals(paramValue)) {
                        return false;
                    }
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Инициализационный лог.
     */
    public PublicEndpointsConfig() {
        log.info("[PUBLIC_ENDPOINTS] Загружено {} публичных endpoints: {}",
                PUBLIC_ENDPOINTS.size(), PUBLIC_ENDPOINTS);
    }
}
