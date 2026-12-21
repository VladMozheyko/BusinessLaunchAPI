package dev.codelad.lunchservice.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Запрос на отправку push-уведомления.
 * Совместим с SendNotificationRequest Notification Service.
 * 
 * Поля соответствуют SendNotificationRequest Notification Service
 * для корректной сериализации через Feign (JSON).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendNotificationRequest {

    /**
     * Заголовок уведомления.
     */
    private String title;

    /**
     * Текст уведомления (тело).
     */
    private String body;

    /**
     * Список UUID пользователей-получателей.
     */
    private List<UUID> userIds;

    /**
     * Канал уведомления: SYSTEM или MARKETING.
     */
    private String channel;

    /**
     * Высокий приоритет отправки.
     */
    @Builder.Default
    private boolean highPriority = false;

    /**
     * URL изображения для уведомления.
     */
    private String imageUrl;

    /**
     * Collapse key для группировки уведомлений.
     */
    private String collapseKey;

    /**
     * Дополнительные данные.
     */
    private Map<String, Object> data;
}
