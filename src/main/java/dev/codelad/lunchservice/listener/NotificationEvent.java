package dev.codelad.lunchservice.listener;

import dev.codelad.lunchservice.enums.NotificationEventType;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.context.ApplicationEvent;

import java.util.Map;
import java.util.UUID;

/**
 * Spring Event для отправки уведомлений.
 * <p>
 * Как работает:
 * 1. Сервисы (LunchBookingService, ComboBookingService) публикуют NotificationEvent (через NotificationEventPublisher)
 * 2. NotificationEventListener получает событие и асинхронно отправляет push через Notification Service
 * <p>
 * Это чистая архитектура — LunchService не знает про Notification Service напрямую.
 * <p>
 * Два идентификатора пользователя:
 * - userId — внутренний UUID из БД этого сервиса (null для Bar Auth пользователей)
 * - usrId — externalId из JWT (userUuid для Base Auth, user_id для Bar Auth)
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Builder
public class NotificationEvent extends ApplicationEvent {

    /**
     * Внутренний UUID пользователя из БД этого сервиса.
     * null для пользователей Bar Auth (гости без регистрации).
     */
    private final UUID userId;

    /**
     * Внешний идентификатор пользователя из JWT.
     * - userUuid (UUID как String) для Base Auth
     * - user_id (числовой ID как String: "1001", "2001") для Bar Auth
     */
    private final String usrId;

    /**
     * Тип события (BOOKING_CREATED, BOOKING_CANCELLED, etc.)
     */
    private final NotificationEventType eventType;

    /**
     * Заголовок уведомления (будет заполнен шаблоном)
     */
    private final String title;

    /**
     * Текст уведомления (будет заполнен шаблоном)
     */
    private final String message;

    /**
     * Дополнительные данные для шаблона:
     * - venue — название ресторана
     * - bookingId — ID брони
     * - time — время брони
     * - и другие
     */
    private final Map<String, String> templateData;

    /**
     * Создаёт событие для бронирования.
     *
     * @param userId — внутренний UUID пользователя
     * @param usrId — внешний идентификатор пользователя из JWT
     * @param eventType — тип события
     * @param title — заголовок
     * @param message — текст
     * @param templateData — данные для шаблона
     */
    public static NotificationEvent forBooking(
            UUID userId,
            String usrId,
            NotificationEventType eventType,
            String title,
            String message,
            Map<String, String> templateData
    ) {
        return NotificationEvent.builder()
                .userId(userId)
                .usrId(usrId)
                .eventType(eventType)
                .title(title)
                .message(message)
                .templateData(templateData)
                .build();
    }

    /**
     * Конструктор для ApplicationEvent.
     * Spring требует source в конструкторе.
     */
    public NotificationEvent(
            UUID userId,
            String usrId,
            NotificationEventType eventType,
            String title,
            String message,
            Map<String, String> templateData
    ) {
        super(new Object()); // Spring Event требует source
        this.userId = userId;
        this.usrId = usrId;
        this.eventType = eventType;
        this.title = title;
        this.message = message;
        this.templateData = templateData;
    }
}
