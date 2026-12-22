package dev.codelad.lunchservice.listener;

import dev.codelad.lunchservice.enums.NotificationEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Публикатор событий уведомлений.
 * <p>
 * Как работает:
 * 1. Сервисы (LunchBookingService, ComboBookingService) вызывают notificationEventPublisher.publishEvent()
 * 2. EventPublisher отправляет NotificationEvent слушателям (NotificationEventListener)
 * 3. NotificationEventListener обрабатывает событие асинхронно после коммита транзакции (AFTER_COMMIT)
 * <p>
 * LunchService НЕ знает про Notification Service — он просто публикует события.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * Публикует событие отправки уведомления.
     * Универсальный метод для всех типов бронирований.
     * 
     * @param userId — внутренний UUID пользователя из БД (null для Bar Auth)
     * @param usrId — внешний идентификатор пользователя из JWT (userUuid или user_id)
     * @param eventType — тип события
     * @param title — заголовок уведомления
     * @param message — текст уведомления
     * @param templateData — дополнительные данные для шаблона
     */
    public void publishEvent(
            UUID userId,
            String usrId,
            NotificationEventType eventType,
            String title,
            String message,
            Map<String, String> templateData
    ) {
        NotificationEvent event = NotificationEvent.forBooking(
                userId,
                usrId,
                eventType,
                title,
                message,
                templateData
        );

        eventPublisher.publishEvent(event);

        log.info("[NOTIFICATION_EVENT] Published event: type={}, userId={}, usrId={}", 
                eventType, userId, usrId);
    }
}
