package dev.codelad.lunchservice.enums;

/**
 * Группы событий уведомлений.
 * Используются Notification Service для маршрутизации и категоризации уведомлений.
 * 
 * Аналог NotificationEventGroup из Reservation Service.
 */
public enum NotificationEventGroup {

    /**
     * События бронирования обедов (Lunch Booking)
     */
    LUNCH_BOOKING("lunch-booking"),

    /**
     * События бронирования комбо-наборов (Combo Booking)
     */
    COMBO_BOOKING("combo-booking");

    private final String code;

    NotificationEventGroup(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
