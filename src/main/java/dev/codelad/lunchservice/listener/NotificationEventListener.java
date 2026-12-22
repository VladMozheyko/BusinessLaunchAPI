package dev.codelad.lunchservice.listener;

import dev.codelad.lunchservice.dto.request.SendNotificationRequest;
import dev.codelad.lunchservice.dto.response.NotificationResponse;
import dev.codelad.lunchservice.enums.NotificationChannel;
import dev.codelad.lunchservice.enums.NotificationEventType;
import dev.codelad.lunchservice.repository.NotificationFeignClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Слушатель событий уведомлений.
 * <p>
 * Как работает:
 * 1. NotificationEventPublisher публикует NotificationEvent
 * 2. Этот слушатель получает событие через @TransactionalEventListener (AFTER_COMMIT) —
 *    уведомление отправляется только если транзакция успешно закоммичена
 * 3. Метод handleNotificationEvent помечен @Async("notificationExecutor") — выполняется в dedicated thread pool
 * 4. Слушатель определяет channel и priority на основе eventType
 * 5. Отправляет запрос через NotificationFeignClient к Notification Service
 * <p>
 * Почему AFTER_COMMIT?
 * - Если транзакция откатится после публикации события, push не уйдёт
 * - Пользователь не получит уведомление о броне, которой не существует
 * <p>
 * Почему @Async?
 * - Не блокируем основной поток обработки запроса
 * - Пользователь не ждёт, пока отправится push-уведомление
 * - Если Notification Service недоступен — не ломает основной функционал
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationFeignClient notificationFeignClient;

    /**
     * Обрабатывает событие отправки уведомления.
     * Выполняется асинхронно после коммита транзакции.
     *
     * @param event — событие с данными уведомления
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("notificationExecutor")
    public void handleNotificationEvent(NotificationEvent event) {
        log.info("[NOTIFICATION_LISTENER] Received event: type={}, userId={}, usrId={}", 
                event.getEventType(), event.getUserId(), event.getUsrId());

        try {
            // 1. Определяем channel и priority на основе eventType
            NotificationChannel channel = determineChannel(event.getEventType());
            boolean highPriority = isHighPriority(event.getEventType());

            // 2. Создаём запрос для Notification Service
            SendNotificationRequest request = buildNotificationRequest(event, channel, highPriority);

            // 3. Отправляем через Feign-клиент (требует X-Internal-Service-Key header)
            ResponseEntity<NotificationResponse> response = notificationFeignClient.createNotification(request);

            // 4. Обрабатываем ответ
            if (response.getBody() != null) {
                NotificationResponse body = response.getBody();
                log.info("[NOTIFICATION_SENT] Success: type={}, userId={}, notificationId={}, status={}",
                        event.getEventType(),
                        event.getUserId(),
                        body.getId(),
                        body.getStatus());
            } else {
                log.error("[NOTIFICATION_FAILED] Failed: type={}, userId={}, response body is null",
                        event.getEventType(),
                        event.getUserId());
            }

        } catch (Exception e) {
            // Если Notification Service недоступен — логируем, но не бросаем исключение
            // Это не должно ломать основной функционал LunchService
            log.error("[NOTIFICATION_ERROR] Failed to send notification: type={}, userId={}, error={}",
                    event.getEventType(),
                    event.getUserId(),
                    e.getMessage(),
                    e);
        }
    }

    /**
     * Определяет канал уведомления на основе типа события.
     * 
     * @param eventType — тип события
     * @return канал уведомления
     */
    private NotificationChannel determineChannel(NotificationEventType eventType) {
        // Все события бронирования — системные
        return NotificationChannel.SYSTEM;
    }

    /**
     * Определяет, является ли событие приоритетным.
     * 
     * @param eventType — тип события
     * @return true если событие приоритетное
     */
    private boolean isHighPriority(NotificationEventType eventType) {
        // Отмены бронирований администратором — приоритетные
        return eventType == NotificationEventType.BOOKING_CANCELLED_BY_ADMIN
                || eventType == NotificationEventType.COMBO_BOOKING_CANCELLED_BY_ADMIN;
    }

    /**
     * Строит SendNotificationRequest из события.
     * 
     * @param event — событие уведомления
     * @param channel — канал уведомления
     * @param highPriority — флаг приоритета
     * @return готовый запрос для Notification Service
     */
    private SendNotificationRequest buildNotificationRequest(
            NotificationEvent event,
            NotificationChannel channel,
            boolean highPriority) {

        SendNotificationRequest request = new SendNotificationRequest();
        request.setTitle(event.getTitle());
        request.setBody(event.getMessage() != null ? event.getMessage() : "");

        // Формируем список userIds из двух источников:
        // - userId: внутренний UUID из БД (может быть null для Bar Auth)
        // - usrId: внешний ID из JWT (userUuid или user_id)
        List<UUID> userIds = new ArrayList<>();
        
        // Добавляем внутренний UUID (если есть)
        if (event.getUserId() != null) {
            userIds.add(event.getUserId());
        }
        
        // Добавляем внешний ID (если есть и не совпадает с userId)
        if (event.getUsrId() != null && !event.getUsrId().isBlank()) {
            try {
                // Пробуем парсить как UUID (для Base Auth: userUuid)
                UUID externalId = UUID.fromString(event.getUsrId());
                if (!userIds.contains(externalId)) {
                    userIds.add(externalId);
                }
            } catch (IllegalArgumentException e) {
                // Числовой ID (Bar Auth: 1001, 2001) — не UUID
                // Notification Service должен обработать это separately
                log.debug("[NOTIFICATION_BUILD] usrId is not UUID (Bar Auth): {}", event.getUsrId());
            }
        }
        
        request.setUserIds(userIds);

        // Преобразуем templateData из Map<String, String> в Map<String, Object>
        Map<String, Object> dataMap = new HashMap<>();
        if (event.getTemplateData() != null) {
            dataMap.putAll(event.getTemplateData());
        }
        // Добавляем group — аналогично Reservation Service
        dataMap.put("group", event.getEventType().getGroup().getCode());
        request.setData(dataMap);

        request.setChannel(channel.name());
        request.setHighPriority(highPriority);
        request.setCollapseKey(event.getEventType().name());

        return request;
    }
}
