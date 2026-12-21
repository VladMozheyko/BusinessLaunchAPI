package dev.codelad.lunchservice.enums;

/**
 * Каналы отправки уведомлений.
 * <p>
 * Используются Notification Service для маршрутизации push-уведомлений.
 */
public enum NotificationChannel {

    /**
     * Системные уведомления (бронирования, отмены, подтверждения).
     */
    SYSTEM,

    /**
     * Маркетинговые уведомления (акции, спецпредложения).
     */
    MARKETING
}
