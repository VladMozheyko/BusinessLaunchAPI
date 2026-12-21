package dev.codelad.lunchservice.enums;

/**
 * Типы событий, которые могут вызывать уведомления.
 * Используются для определения шаблонов сообщений и логики отправки.
 * 
 * Каждый тип события относится к определённой группе (LUNCH_BOOKING или COMBO_BOOKING),
 * что позволяет Notification Service корректно маршрутизировать и категоризировать уведомления.
 */
public enum NotificationEventType {

    // ==================== LUNCH BOOKING EVENTS ====================

    /**
     * Пользователь создал бронь обеда
     */
    BOOKING_CREATED("Бронь создана", "Ваша бронь в {venue} создана", NotificationEventGroup.LUNCH_BOOKING),

    /**
     * Пользователь отменил бронь (по коду или по телефону)
     */
    BOOKING_CANCELLED("Бронь отменена", "Ваша бронь в {venue} отменена", NotificationEventGroup.LUNCH_BOOKING),

    /**
     * Администратор отменил бронь
     */
    BOOKING_CANCELLED_BY_ADMIN("Бронь отменена админом", "Ваша бронь в {venue} отменена администратором", NotificationEventGroup.LUNCH_BOOKING),

    /**
     * Администратор одобрил бронь
     */
    BOOKING_APPROVED("Бронь одобрена", "Ваша бронь в {venue} одобрена", NotificationEventGroup.LUNCH_BOOKING),

    /**
     * Бронь завершена (пользователь посетил заведение)
     */
    BOOKING_COMPLETED("Бронь завершена", "Ваша бронь в {venue} завершена. Спасибо, что пришли!", NotificationEventGroup.LUNCH_BOOKING),

    // ==================== COMBO BOOKING EVENTS ====================

    /**
     * Пользователь создал бронь комбо-набора
     */
    COMBO_BOOKING_CREATED("Комбо-бронь создана", "Ваша бронь комбо-набора в {venue} создана", NotificationEventGroup.COMBO_BOOKING),

    /**
     * Пользователь отменил бронь комбо-набора
     */
    COMBO_BOOKING_CANCELLED("Комбо-бронь отменена", "Ваша бронь комбо-набора в {venue} отменена", NotificationEventGroup.COMBO_BOOKING),

    /**
     * Администратор отменил бронь комбо-набора
     */
    COMBO_BOOKING_CANCELLED_BY_ADMIN("Комбо-бронь отменена админом", "Ваша бронь комбо-набора в {venue} отменена администратором", NotificationEventGroup.COMBO_BOOKING),

    /**
     * Администратор одобрил бронь комбо-набора
     */
    COMBO_BOOKING_APPROVED("Комбо-бронь одобрена", "Ваша бронь комбо-набора в {venue} одобрена", NotificationEventGroup.COMBO_BOOKING),

    /**
     * Бронь комбо-набора завершена
     */
    COMBO_BOOKING_COMPLETED("Комбо-бронь завершена", "Ваша бронь комбо-набора в {venue} завершена. Спасибо, что пришли!", NotificationEventGroup.COMBO_BOOKING);

    /**
     * Краткое название события (для логов)
     */
    private final String shortName;

    /**
     * Шаблон заголовка уведомления (будет заполнен данными)
     */
    private final String titleTemplate;

    /**
     * Группа события (LUNCH_BOOKING, COMBO_BOOKING)
     * Используется Notification Service для маршрутизации и категоризации.
     */
    private final NotificationEventGroup group;

    NotificationEventType(String shortName, String titleTemplate, NotificationEventGroup group) {
        this.shortName = shortName;
        this.titleTemplate = titleTemplate;
        this.group = group;
    }

    public String getShortName() {
        return shortName;
    }

    public String getTitleTemplate() {
        return titleTemplate;
    }

    /**
     * Получить группу события.
     */
    public NotificationEventGroup getGroup() {
        return group;
    }
}
