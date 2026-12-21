package dev.codelad.lunchservice.config;

import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Конфигурация Feign-клиентов для LunchService.
 * 
 * Содержит:
 * - RequestInterceptor для добавления заголовка X-Internal-Service-Key
 * - Retryer для повторных попыток при временных ошибках
 * - ErrorDecoder для обработки ошибок Notification Service
 */
@Configuration
@Slf4j
@EnableFeignClients
public class FeignConfig {

    @Value("${notification.service.api-key}")
    private String apiKey;

    /**
     * Interceptor для всех Feign-клиентов.
     * Автоматически добавляет заголовок X-Internal-Service-Key к запросам.
     * 
     * Этот заголовок используется Notification Service для аутентификации
     * внутренних микросервисов (LunchService).
     */
    @Bean
    public RequestInterceptor notificationServiceInterceptor() {
        return template -> {
            if (apiKey != null && !apiKey.isBlank()) {
                template.header("X-Internal-Service-Key", apiKey);
                log.debug("[FEIGN] Added X-Internal-Service-Key header to: {}", template.url());
            }
        };
    }

    /**
     * Retryer для повторных попыток при временных ошибках.
     * 
     * Параметры:
     * - initialInterval: 1000 мс (начальный интервал)
     * - maxInterval: 5000 мс (максимальный интервал)
     * - multiplier: 3.0 (множитель для увеличения интервала)
     */
    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(1000, 5000, 3);
    }

    /**
     * Кастомный ErrorDecoder для логирования ошибок от Notification Service.
     */
    @Bean
    public ErrorDecoder notificationErrorDecoder() {
        return new ErrorDecoder.Default();
    }
}
