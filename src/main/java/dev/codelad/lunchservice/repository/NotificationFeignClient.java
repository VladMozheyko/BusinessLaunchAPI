package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.config.FeignConfig;
import dev.codelad.lunchservice.dto.request.SendNotificationRequest;
import dev.codelad.lunchservice.dto.response.NotificationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Feign-клиент для вызовов Notification Service.
 * 
 * Как работает:
 * - name = "notification-service" — имя сервиса в Kubernetes DNS / Service Discovery
 * - path = "/api" — базовый путь к API Notification Service
 * - url — переопределяет имя сервиса для локальной разработки
 * 
 * lunch-service -> notification-service:8082/api/send
 * 
 * Endpoint /api/notifications/send — требует заголовок X-Internal-Service-Key (добавляется FeignConfig).
 */
@FeignClient(
        name = "notification-service",
        path = "/api",
        url = "${notification.service.url:http://localhost:8082}",
        configuration = FeignConfig.class
)
public interface NotificationFeignClient {

    /**
     * Отправить push-уведомление.
     * 
     * Notification Service сам найдёт устройства пользователя и отправит push.
     * 
     * @param request — тело запроса с данными уведомления
     * @return ответ от Notification Service
     */
    @PostMapping("/notifications/send")
    ResponseEntity<NotificationResponse> createNotification(
            @RequestBody SendNotificationRequest request
    );

    /**
     * Получить статус уведомления по ID (light version).
     * 
     * @param id — ID уведомления
     * @return статус уведомления
     */
    @GetMapping("/notifications/{id}/status")
    ResponseEntity<NotificationResponse> getNotificationStatus(
            @PathVariable("id") Long id
    );

    /**
     * Получить полное уведомление по ID.
     * 
     * @param id — ID уведомления
     * @return полное уведомление с метриками
     */
    @GetMapping("/notifications/{id}/status/full")
    ResponseEntity<NotificationResponse> getNotificationFullStatus(
            @PathVariable("id") Long id
    );
}
