package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.constant.Messages;
import dev.codelad.lunchservice.exception.BookingConflictException;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.repository.UserRepository;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.UUID;

/**
 * Абстрактный базовый сервис для управления бронированиями.
 * Содержит общую логику отмены, подтверждения, завершения и отметки неявки
 * для всех типов бронирований (LunchBooking, ComboBooking и др.).
 *
 * @param <T> тип сущности бронирования
 */
@Slf4j
@RequiredArgsConstructor
public abstract class AbstractBookingService<T> {

    protected final SecurityContextHelper securityContextHelper;
    protected final UserRepository userRepository;
    protected final VenueSettingsService venueSettingsService;
    protected final NotificationService notificationService;

    // ==================== Abstract methods (must be implemented by concrete classes) ====================

    /**
     * Получить статус бронирования.
     */
    protected abstract Object getBookingStatus(T booking);

    /**
     * Установить статус бронирования.
     */
    protected abstract void setBookingStatus(T booking, Object status);

    /**
     * Найти бронирование по ID.
     */
    protected abstract java.util.Optional<T> findBookingById(UUID id);

    /**
     * Найти бронирование по коду отмены.
     */
    protected abstract java.util.Optional<T> findBookingByCancelCode(String cancelCode);

    /**
     * Сохранить бронирование.
     */
    protected abstract T saveBooking(T booking);

    /**
     * Получить ID заведения из бронирования.
     */
    protected abstract Long getVenueId(T booking);

    /**
     * Получить ID пользователя из бронирования.
     */
    protected abstract UUID getUserId(T booking);

    /**
     * Получить репозиторий бронирований (для concrete classes that need it).
     */
    protected abstract Object getBookingRepository();

    /**
     * Получить класс статуса (возвращает PENDING статус для проверки).
     */
    protected abstract Object getStatusClass();

    /**
     * Получить название заведения из бронирования.
     */
    protected abstract String getBookingVenueName(T booking);

    /**
     * Отправить уведомление о создании бронирования.
     */
    protected abstract void sendCreatedNotification(T booking, String venueName);

    /**
     * Отправить уведомление об отмене бронирования.
     */
    protected abstract void sendCancelledNotification(T booking, String venueName);

    /**
     * Отправить уведомление об отмене бронирования админом.
     */
    protected abstract void sendCancelledByAdminNotification(T booking, String venueName);

    /**
     * Отправить уведомление об одобрении бронирования.
     */
    protected abstract void sendApprovedNotification(T booking, String venueName);

    /**
     * Отправить уведомление о завершении бронирования.
     */
    protected abstract void sendCompletedNotification(T booking, String venueName);

    /**
     * Рассчитать время истечения бронирования.
     */
    protected abstract Instant calculateExpiredAt(T booking, int graceMinutes);

    // ==================== Common methods ====================

    /**
     * Отменить бронирование по коду отмены.
     *
     * @param cancelCode код отмены
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование уже отменено или выполнено
     */
    public T cancelByCode(String cancelCode) {
        var bookingOpt = findBookingByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        T booking = bookingOpt.get();

        if (getBookingStatus(booking).equals("CANCELLED")) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_CANCELLED, booking.toString()));
        }

        if (getBookingStatus(booking).equals("COMPLETED")) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_COMPLETED, booking.toString()));
        }

        setBookingStatus(booking, "CANCELLED");
        T cancelled = saveBooking(booking);

        log.info("[BOOKING_CANCELLED] Бронирование {} отменено по коду: {}",
                cancelled, cancelCode);

        sendCancelledNotification(cancelled, getBookingVenueName(cancelled));

        return cancelled;
    }

    /**
     * Отменить бронирование по коду и номеру телефона.
     * Для незарегистрированных пользователей (гостей).
     *
     * @param cancelCode  код отмены
     * @param phoneNumber номер телефона
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено или номер не совпадает
     * @throws BookingConflictException если бронирование уже отменено или выполнено
     */
    public T cancelByCodeAndPhone(String cancelCode, String phoneNumber) {
        var bookingOpt = findBookingByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        T booking = bookingOpt.get();

        // Проверка совпадения номера телефона
        if (!getPhoneNumber(booking).equals(phoneNumber)) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND_OR_PHONE_MISMATCH, cancelCode));
        }

        if (getBookingStatus(booking).equals("CANCELLED")) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_CANCELLED, booking.toString()));
        }

        if (getBookingStatus(booking).equals("COMPLETED")) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_COMPLETED, booking.toString()));
        }

        setBookingStatus(booking, "CANCELLED");
        T cancelled = saveBooking(booking);

        log.info("[BOOKING_CANCELLED] Бронирование {} отменено по коду и телефону", cancelled);

        sendCancelledNotification(cancelled, getBookingVenueName(cancelled));

        return cancelled;
    }

    /**
     * Подтвердить бронирование (PENDING -> APPROVED).
     *
     * @param bookingId ID бронирования
     * @return подтверждённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе PENDING
     */
    public T approveBooking(UUID bookingId) {
        var bookingOpt = findBookingById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        T booking = bookingOpt.get();

        if (!getBookingStatus(booking).equals(getStatusClass())) {
            throw new BookingConflictException(
                    String.format(Messages.APPROVE_PENDING_ONLY, getBookingStatus(booking)));
        }

        setBookingStatus(booking, "APPROVED");
        // Устанавливаем время истечения: время слота + grace period заведения
        setExpiredAt(booking, calculateExpiredAt(booking, venueSettingsService.getNoShowGracePeriodMinutes(getVenueId(booking))));
        T approved = saveBooking(booking);

        log.info("[BOOKING_APPROVED] Бронирование {} подтверждено: venue={}, time={}",
                approved, getVenueId(approved));

        sendApprovedNotification(approved, getBookingVenueName(approved));

        return approved;
    }

    /**
     * Выполнить бронирование (APPROVED -> COMPLETED).
     *
     * @param bookingId ID бронирования
     * @return выполненное бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе APPROVED
     */
    public T completeBooking(UUID bookingId) {
        var bookingOpt = findBookingById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        T booking = bookingOpt.get();

        if (!getBookingStatus(booking).equals("APPROVED")) {
            throw new BookingConflictException(
                    String.format(Messages.COMPLETE_APPROVED_ONLY, getBookingStatus(booking)));
        }

        setBookingStatus(booking, "COMPLETED");
        T completed = saveBooking(booking);

        log.info("[BOOKING_COMPLETED] Бронирование {} выполнено: venue={}, time={}",
                completed, getVenueId(completed));

        sendCompletedNotification(completed, getBookingVenueName(completed));

        return completed;
    }

    /**
     * Отменить бронирование админом (PENDING или APPROVED -> CANCELLED).
     *
     * @param bookingId ID бронирования
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе PENDING или APPROVED
     */
    public T cancelByAdmin(UUID bookingId) {
        var bookingOpt = findBookingById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        T booking = bookingOpt.get();

        Object status = getBookingStatus(booking);
        if (!status.equals(getStatusClass()) && !"APPROVED".equals(status)) {
            throw new BookingConflictException(
                    String.format(Messages.CANCEL_PENDING_OR_APPROVED_ONLY, status));
        }

        setBookingStatus(booking, "CANCELLED");
        T cancelled = saveBooking(booking);

        log.info("[BOOKING_CANCELLED_BY_ADMIN] Бронирование {} отменено админом: venue={}, time={}",
                cancelled, getVenueId(cancelled));

        sendCancelledByAdminNotification(cancelled, getBookingVenueName(cancelled));

        return cancelled;
    }

    /**
     * Отметить бронирование как NO_SHOW (неявка).
     * Только для администраторов.
     *
     * @param bookingId ID бронирования
     * @return отмеченное бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование уже COMPLETED или CANCELLED
     */
    public T markNoShow(UUID bookingId) {
        var bookingOpt = findBookingById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        T booking = bookingOpt.get();

        Object status = getBookingStatus(booking);
        if (status.equals("COMPLETED") || status.equals("CANCELLED")) {
            throw new BookingConflictException(
                    String.format(Messages.NO_SHOW_NOT_ALLOWED_FOR_STATUS, status));
        }

        setBookingStatus(booking, "NO_SHOW");

        // Increment noShowCount для пользователя
        UUID userId = getUserId(booking);
        if (userId != null) {
            var userOpt = userRepository.findByExternalId(userId.toString());
            if (userOpt.isPresent()) {
                dev.codelad.lunchservice.entity.User user = userOpt.get();
                user.setNoShowCount((user.getNoShowCount() != null ? user.getNoShowCount() : 0) + 1);
                userRepository.save(user);
            }
        }

        T marked = saveBooking(booking);
        log.info("[BOOKING_NO_SHOW] Бронирование {} отмечено как неявка", bookingId);

        return marked;
    }

    /**
     * Преобразовать externalId в UUID.
     * externalId может быть UUID (из Auth Service) или числовым ID (из Bar Auth).
     * Для числовых ID ищет User по externalId и возвращает user.getId().
     */
    protected UUID parseExternalId(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(externalId);
        } catch (IllegalArgumentException e) {
            // Не UUID - вероятно, числовой ID из Bar Auth
            // Ищем User по externalId и возвращаем его UUID
            var userOpt = userRepository.findByExternalId(externalId);
            if (userOpt.isPresent()) {
                return userOpt.get().getId();
            }
            log.warn("[PARSE_EXTERNAL_ID] User не найден для externalId: {}", externalId);
            return null;
        }
    }

    // ==================== Abstract helper methods for phone and expiredAt ====================

    /**
     * Получить номер телефона из бронирования.
     */
    protected abstract String getPhoneNumber(T booking);

    /**
     * Установить время истечения бронирования.
     */
    protected abstract void setExpiredAt(T booking, Instant expiredAt);
}
