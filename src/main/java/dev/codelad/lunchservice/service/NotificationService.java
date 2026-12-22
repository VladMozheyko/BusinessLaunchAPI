package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.enums.NotificationEventType;
import dev.codelad.lunchservice.listener.NotificationEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Сервис для отправки push-уведомлений.
 * <p>
 * Вызывается с propagation = REQUIRES_NEW, чтобы уведомления не влияли на основную транзакцию.
 * Если notification service упадёт (timeout, network error), основная операция (создание брони и т.д.)
 * останется успешной.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationEventPublisher notificationEventPublisher;

    /**
     * Отправить уведомление о создании бронирования ланча.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingCreated(UUID userId, String externalId, String venueName, String bookingId, int totalGuests) {
        try {
            Map<String, String> templateData = Map.of(
                    "venue", venueName,
                    "bookingId", bookingId,
                    "time", "",
                    "guests", String.valueOf(totalGuests)
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.BOOKING_CREATED,
                    "Бронь создана",
                    "Ваша бронь в " + venueName + " создана. Гостей: " + totalGuests,
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send booking created notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об отмене бронирования ланча.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingCancelled(UUID userId, String externalId, String venueName, String bookingId) {
        try {
            Map<String, String> templateData = Map.of(
                    "venue", venueName,
                    "bookingId", bookingId
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.BOOKING_CANCELLED,
                    "Бронь отменена",
                    "Ваша бронь в " + venueName + " отменена.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send booking cancelled notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об отмене бронирования админом.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingCancelledByAdmin(UUID userId, String externalId, String venueName, String bookingId) {
        try {
            Map<String, String> templateData = Map.of(
                    "venue", venueName,
                    "bookingId", bookingId
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.BOOKING_CANCELLED_BY_ADMIN,
                    "Бронь отменена админом",
                    "Ваша бронь в " + venueName + " отменена администратором.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send booking cancelled by admin notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об одобрении бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingApproved(UUID userId, String externalId, String venueName, String bookingId) {
        try {
            Map<String, String> templateData = Map.of(
                    "venue", venueName,
                    "bookingId", bookingId
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.BOOKING_APPROVED,
                    "Бронь одобрена",
                    "Ваша бронь в " + venueName + " одобрена.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send booking approved notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление о завершении бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingCompleted(UUID userId, String externalId, String venueName, String bookingId) {
        try {
            Map<String, String> templateData = Map.of(
                    "venue", venueName,
                    "bookingId", bookingId
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.BOOKING_COMPLETED,
                    "Бронь завершена",
                    "Ваша бронь в " + venueName + " завершена. Спасибо, что пришли!",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send booking completed notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление о создании комбо-бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendComboBookingCreated(UUID userId, String externalId, String bookingId, int totalGuests) {
        try {
            Map<String, String> templateData = Map.of(
                    "bookingId", bookingId,
                    "guests", String.valueOf(totalGuests)
            );
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.COMBO_BOOKING_CREATED,
                    "Комбо-бронь создана",
                    "Ваша бронь комбо-набора создана. Гостей: " + totalGuests,
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send combo booking created notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об отмене комбо-бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendComboBookingCancelled(UUID userId, String externalId, String bookingId) {
        try {
            Map<String, String> templateData = Map.of("bookingId", bookingId);
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.COMBO_BOOKING_CANCELLED,
                    "Комбо-бронь отменена",
                    "Ваша бронь комбо-набора отменена.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send combo booking cancelled notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об отмене комбо-бронирования админом.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendComboBookingCancelledByAdmin(UUID userId, String externalId, String bookingId) {
        try {
            Map<String, String> templateData = Map.of("bookingId", bookingId);
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.COMBO_BOOKING_CANCELLED_BY_ADMIN,
                    "Комбо-бронь отменена админом",
                    "Ваша бронь комбо-набора отменена администратором.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send combo booking cancelled by admin notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление об одобрении комбо-бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendComboBookingApproved(UUID userId, String externalId, String bookingId) {
        try {
            Map<String, String> templateData = Map.of("bookingId", bookingId);
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.COMBO_BOOKING_APPROVED,
                    "Комбо-бронь одобрена",
                    "Ваша бронь комбо-набора одобрена.",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send combo booking approved notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }

    /**
     * Отправить уведомление о завершении комбо-бронирования.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendComboBookingCompleted(UUID userId, String externalId, String bookingId) {
        try {
            Map<String, String> templateData = Map.of("bookingId", bookingId);
            notificationEventPublisher.publishEvent(
                    userId, externalId, NotificationEventType.COMBO_BOOKING_COMPLETED,
                    "Комбо-бронь завершена",
                    "Ваша бронь комбо-набора завершена. Спасибо, что пришли!",
                    templateData
            );
        } catch (Exception e) {
            log.error("[NOTIFICATION_ERROR] Failed to send combo booking completed notification: bookingId={}, error={}",
                    bookingId, e.getMessage(), e);
        }
    }
}
