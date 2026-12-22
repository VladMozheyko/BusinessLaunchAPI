package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.constant.Messages;
import dev.codelad.lunchservice.dto.request.CreateComboBookingRequest;
import dev.codelad.lunchservice.entity.*;
import dev.codelad.lunchservice.enums.ComboBookingStatus;
import dev.codelad.lunchservice.exception.BookingConflictException;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.repository.ComboBookingRepository;
import dev.codelad.lunchservice.repository.ComboRepository;
import dev.codelad.lunchservice.repository.DishRepository;
import dev.codelad.lunchservice.repository.UserRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import dev.codelad.lunchservice.repository.VenueScheduleRepository;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.util.VenueScheduleUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

/**
 * Сервис для управления бронированиями комбо-наборов.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComboBookingService {

    private final ComboBookingRepository comboBookingRepository;
    private final ComboRepository comboRepository;
    private final DishRepository dishRepository;
    private final VenueProfileRepository venueProfileRepository;
    private final VenueScheduleRepository venueScheduleRepository;
    private final SecurityContextHelper securityContextHelper;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final VenueSettingsService venueSettingsService;

    /**
     * Создать бронирование комбо-набора.
     */
    @Transactional
    public ComboBooking createComboBooking(CreateComboBookingRequest request) {
        // 1. Проверка существования заведения
        var venue = validateVenue(request.getVenueId());

        // 2. Проверка рабочего времени заведения
        VenueScheduleUtils.checkVenueSchedule(
                venueScheduleRepository, venue.getId(), request.getDate(), request.getTime());

        // 3. Валидация позиций комбо и создание сущностей
        List<ComboBookingItem> items = new ArrayList<>();
        int totalGuests = 0;

        for (CreateComboBookingRequest.ComboItemRequest itemRequest : request.getItems()) {
            ComboBookingItem item = processComboItem(itemRequest, request.getVenueId(), request.getDate());
            items.add(item);
            totalGuests += itemRequest.getQuantity();
        }

        // 4. Проверка общего количества гостей
        validateTotalGuests(totalGuests);

        // 5. Создание бронирования
        ComboBooking booking = buildBooking(request, items);

        ComboBooking saved = comboBookingRepository.save(booking);
        log.info("[COMBO_BOOKING_CREATED] Бронирование {} создано: venue={}, date={}, time={}, guests={}",
                saved.getId(), request.getVenueId(), request.getDate(), request.getTime(), totalGuests);

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingCreatedNotificationAsync(saved, request.getVenueId());

        return saved;
    }

    /**
     * Проверить существование заведения.
     */
    private VenueProfile validateVenue(Long venueId) {
        return venueProfileRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format(Messages.VENUE_NOT_FOUND, venueId)));
    }

    /**
     * Обработать одну позицию комбо.
     */
    private ComboBookingItem processComboItem(
            CreateComboBookingRequest.ComboItemRequest itemRequest, Long venueId, LocalDate slotDate) {

        Combo combo = validateCombo(itemRequest.getComboId(), venueId);
        validateComboDailyLimit(combo.getId(), itemRequest.getQuantity(), slotDate);

        ComboBookingItem item = buildComboItem(combo, itemRequest);

        if (itemRequest.getAddons() != null && !itemRequest.getAddons().isEmpty()) {
            processAddons(item, combo, itemRequest.getAddons());
        }

        return item;
    }

    /**
     * Проверить существование и принадлежность комбо заведению.
     */
    private Combo validateCombo(Long comboId, Long venueId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format(Messages.COMBO_NOT_FOUND, comboId)));

        if (!combo.getVenueProfile().getVenueId().equals(venueId)) {
            throw new BookingConflictException(
                    String.format(Messages.COMBO_NOT_BELONGS_TO_VENUE, comboId, venueId));
        }

        if (!combo.isActive()) {
            throw new BookingConflictException(
                    String.format(Messages.COMBO_UNAVAILABLE, combo.getName()));
        }

        return combo;
    }

    /**
     * Построить позицию заказа комбо.
     */
    private ComboBookingItem buildComboItem(
            Combo combo, CreateComboBookingRequest.ComboItemRequest itemRequest) {
        return ComboBookingItem.builder()
                .comboId(combo.getId())
                .comboName(combo.getName())
                .quantity(itemRequest.getQuantity())
                .priceAtOrder(combo.getPrice())
                .addons(new ArrayList<>())
                .build();
    }

    /**
     * Обработать дополнения к комбо.
     */
    private void processAddons(
            ComboBookingItem item, Combo combo, List<CreateComboBookingRequest.ComboAddonRequest> addons) {
        for (CreateComboBookingRequest.ComboAddonRequest addonRequest : addons) {
            Dish dish = validateAddonDish(addonRequest, combo);

            ComboAddon addon = ComboAddon.builder()
                    .dishId(dish.getId())
                    .dishName(dish.getName())
                    .quantity(addonRequest.getQuantity())
                    .priceAtOrder(dish.getPrice() != null ? dish.getPrice() : 0)
                    .build();

            item.getAddons().add(addon);
        }
    }

    /**
     * Проверить существование и валидность блюда-дополнения.
     */
    private Dish validateAddonDish(
            CreateComboBookingRequest.ComboAddonRequest addonRequest, Combo combo) {

        Dish dish = dishRepository.findById(addonRequest.getDishId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format(Messages.DISH_NOT_FOUND, addonRequest.getDishId())));

        if (combo.getAddons().stream().noneMatch(a -> a.getId().equals(dish.getId()))) {
            throw new BookingConflictException(
                    String.format(Messages.ADDON_NOT_VALID, dish.getName(), combo.getName()));
        }

        if (!dish.isAvailable()) {
            throw new BookingConflictException(
                    String.format(Messages.DISH_UNAVAILABLE, dish.getName()));
        }

        return dish;
    }

    /**
     * Проверить общее количество гостей.
     */
    private void validateTotalGuests(int totalGuests) {
        if (totalGuests <= 0) {
            throw new BookingConflictException(Messages.TOTAL_GUESTS_MUST_BE_POSITIVE);
        }
    }

    /**
     * Построить бронирование.
     */
    private ComboBooking buildBooking(
            CreateComboBookingRequest request, List<ComboBookingItem> items) {
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID userId = parseExternalId(externalIdStr);

        ComboBooking booking = ComboBooking.builder()
                .userId(userId)
                .venueId(request.getVenueId())
                .date(request.getDate())
                .time(request.getTime())
                .status(ComboBookingStatus.PENDING)
                .phoneNumber(request.getPhoneNumber())
                .customerName(request.getCustomerName())
                .comment(request.getComment())
                .items(items)
                .build();

        for (ComboBookingItem item : items) {
            item.setComboBooking(booking);
        }

        return booking;
    }

    /**
     * Проверить лимит комбо в день.
     * Границы суток — UTC: сервисы деплоятся с TZ=UTC, суточная отсечка единообразна.
     * <p>
     * Блокировка комбо через findByIdForUpdate для предотвращения race condition.
     */
    private void validateComboDailyLimit(Long comboId, int requestedQuantity, LocalDate slotDate) {
        // Блокируем строку комбо для предотвращения race condition
        Combo combo = comboRepository.findByIdForUpdate(comboId);
        if (combo == null) {
            return;
        }

        Integer dailyLimit = combo.getDailyLimit();

        if (dailyLimit == null || dailyLimit == 0) {
            return; // Без лимита
        }

        // Подсчитать текущие активные заказы на дату слота (границы суток в UTC)
        List<ComboBookingStatus> activeStatuses = List.of(ComboBookingStatus.PENDING, ComboBookingStatus.APPROVED);
        int currentOrders = comboBookingRepository.sumTotalGuestsByComboIdAndDate(
                comboId, activeStatuses, slotDate);

        if (currentOrders + requestedQuantity > dailyLimit) {
            throw new BookingConflictException(
                    String.format(Messages.COMBO_DAILY_LIMIT_EXCEEDED, combo.getName(),
                            dailyLimit - currentOrders, dailyLimit));
        }
    }

    /**
     * Отменить бронирование по коду отмены.
     */
    @Transactional
    public ComboBooking cancelByCode(String cancelCode) {
        var bookingOpt = comboBookingRepository.findByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        ComboBooking booking = bookingOpt.get();

        if (booking.getStatus() == ComboBookingStatus.CANCELLED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_CANCELLED, booking.getId()));
        }

        if (booking.getStatus() == ComboBookingStatus.COMPLETED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_COMPLETED, booking.getId()));
        }

        booking.setStatus(ComboBookingStatus.CANCELLED);
        ComboBooking cancelled = comboBookingRepository.save(booking);

        log.info("[COMBO_BOOKING_CANCELLED] Бронирование {} отменено по коду: {}", cancelled.getId(), cancelCode);

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingCancelledNotificationAsync(cancelled);

        return cancelled;
    }

    /**
     * Отменить бронирование по коду и номеру телефона.
     * Для незарегистрированных пользователей (гостей).
     */
    @Transactional
    public ComboBooking cancelByCodeAndPhone(String cancelCode, String phoneNumber) {
        var bookingOpt = comboBookingRepository.findByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        ComboBooking booking = bookingOpt.get();

        // Проверка совпадения номера телефона
        if (booking.getPhoneNumber() == null || !booking.getPhoneNumber().equals(phoneNumber)) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND_OR_PHONE_MISMATCH, cancelCode));
        }

        if (booking.getStatus() == ComboBookingStatus.CANCELLED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_CANCELLED, booking.getId()));
        }

        if (booking.getStatus() == ComboBookingStatus.COMPLETED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_COMPLETED, booking.getId()));
        }

        booking.setStatus(ComboBookingStatus.CANCELLED);
        ComboBooking cancelled = comboBookingRepository.save(booking);

        log.info("[COMBO_BOOKING_CANCELLED] Бронирование {} отменено по коду и телефону", cancelled.getId());

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingCancelledNotificationAsync(cancelled);

        return cancelled;
    }

    /**
     * Получить все бронирования по номеру телефона.
     */
    @Transactional(readOnly = true)
    public List<ComboBooking> getBookingsByPhone(String phoneNumber) {
        List<ComboBooking> bookings = comboBookingRepository.findByPhoneNumberOrderByCreatedAtDesc(phoneNumber);
        log.info("[COMBO_BOOKINGS_BY_PHONE] Получены бронирования: {} шт.", bookings.size());
        return bookings;
    }

    /**
     * Подтвердить бронирование (PENDING → APPROVED).
     */
    @Transactional
    public ComboBooking approveBooking(java.util.UUID bookingId) {
        var bookingOpt = comboBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        ComboBooking booking = bookingOpt.get();

        if (booking.getStatus() != ComboBookingStatus.PENDING) {
            throw new BookingConflictException(
                    String.format(Messages.APPROVE_PENDING_ONLY, booking.getStatus()));
        }

        booking.setStatus(ComboBookingStatus.APPROVED);
        // Устанавливаем время истечения: время слота + grace period заведения
        booking.setExpiredAt(calculateExpiredAt(booking));
        ComboBooking approved = comboBookingRepository.save(booking);

        log.info("[COMBO_BOOKING_APPROVED] Бронирование {} подтверждено: venue={}, date={}, time={}",
                approved.getId(), approved.getVenueId(), approved.getDate(), approved.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingApprovedNotificationAsync(approved);

        return approved;
    }

    /**
     * Рассчитать время истечения брони: время слота на дату слота
     * + noShowGracePeriodMinutes заведения (по умолчанию 20 минут).
     */
    private Instant calculateExpiredAt(ComboBooking booking) {
        int graceMinutes = venueSettingsService.getNoShowGracePeriodMinutes(booking.getVenueId());
        LocalDateTime slot = LocalDateTime.of(booking.getDate(), booking.getTime());
        return slot.plusMinutes(graceMinutes).toInstant(ZoneOffset.UTC);
    }

    /**
     * Выполнить бронирование (APPROVED → COMPLETED).
     */
    @Transactional
    public ComboBooking completeBooking(java.util.UUID bookingId) {
        var bookingOpt = comboBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        ComboBooking booking = bookingOpt.get();

        if (booking.getStatus() != ComboBookingStatus.APPROVED) {
            throw new BookingConflictException(
                    String.format(Messages.COMPLETE_APPROVED_ONLY, booking.getStatus()));
        }

        booking.setStatus(ComboBookingStatus.COMPLETED);
        ComboBooking completed = comboBookingRepository.save(booking);

        log.info("[COMBO_BOOKING_COMPLETED] Бронирование {} выполнено: venue={}, time={}",
                completed.getId(), completed.getVenueId(), completed.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingCompletedNotificationAsync(completed);

        return completed;
    }

    /**
     * Отменить бронирование админом (PENDING или APPROVED → CANCELLED).
     */
    @Transactional
    public ComboBooking cancelByAdmin(java.util.UUID bookingId) {
        var bookingOpt = comboBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        ComboBooking booking = bookingOpt.get();

        if (booking.getStatus() != ComboBookingStatus.PENDING && booking.getStatus() != ComboBookingStatus.APPROVED) {
            throw new BookingConflictException(
                    String.format(Messages.CANCEL_PENDING_OR_APPROVED_ONLY, booking.getStatus()));
        }

        booking.setStatus(ComboBookingStatus.CANCELLED);
        ComboBooking cancelled = comboBookingRepository.save(booking);

        log.info("[COMBO_BOOKING_CANCELLED_BY_ADMIN] Бронирование {} отменено админом: venue={}, time={}",
                cancelled.getId(), cancelled.getVenueId(), cancelled.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendComboBookingCancelledByAdminNotificationAsync(cancelled);

        return cancelled;
    }

    /**
     * Получить все бронирования текущего пользователя.
     * @return список всех бронирований текущего пользователя
     */
    @Transactional(readOnly = true)
    public List<ComboBooking> getUserBookings() {
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID userId = parseExternalId(externalIdStr);
        List<ComboBooking> bookings = comboBookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
        log.info("[COMBO_USER_BOOKINGS] Получены бронирования для пользователя {}: {} шт.",
                externalIdStr, bookings.size());
        return bookings;
    }

    /**
     * Отметить бронирование как NO_SHOW (неявка).
     * Только для администраторов.
     * @param bookingId ID бронирования
     * @return отмеченное бронирование
     */
    @Transactional
    public ComboBooking markNoShow(java.util.UUID bookingId) {
        var bookingOpt = comboBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        ComboBooking booking = bookingOpt.get();

        if (booking.getStatus() == ComboBookingStatus.COMPLETED || booking.getStatus() == ComboBookingStatus.CANCELLED) {
            throw new BookingConflictException(
                    String.format(Messages.NO_SHOW_NOT_ALLOWED_FOR_STATUS, booking.getStatus()));
        }

        booking.setStatus(ComboBookingStatus.NO_SHOW);

        // Increment noShowCount для пользователя
        if (booking.getUserId() != null) {
            var userOpt = userRepository.findByExternalId(booking.getUserId().toString());
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                user.setNoShowCount((user.getNoShowCount() != null ? user.getNoShowCount() : 0) + 1);
                userRepository.save(user);
            }
        }

        ComboBooking marked = comboBookingRepository.save(booking);
        log.info("[COMBO_BOOKING_NO_SHOW] Бронирование {} отмечено как неявка", bookingId);

        return marked;
    }

    // ==================== Методы для отправки уведомлений ====================

    /**
     * Отправить уведомление о создании комбо-брони (асинхронно, вне транзакции).
     */
    private void sendComboBookingCreatedNotificationAsync(ComboBooking booking, Long venueId) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCreated(userId, externalId, booking.getId().toString(),
                booking.getTotalGuests());
    }

    /**
     * Отправить уведомление об отмене комбо-брони (асинхронно, вне транзакции).
     */
    private void sendComboBookingCancelledNotificationAsync(ComboBooking booking) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCancelled(userId, externalId, booking.getId().toString());
    }

    /**
     * Отправить уведомление об отмене комбо-брони админом (асинхронно, вне транзакции).
     */
    private void sendComboBookingCancelledByAdminNotificationAsync(ComboBooking booking) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCancelledByAdmin(userId, externalId, booking.getId().toString());
    }

    /**
     * Отправить уведомление об одобрении комбо-брони (асинхронно, вне транзакции).
     */
    private void sendComboBookingApprovedNotificationAsync(ComboBooking booking) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingApproved(userId, externalId, booking.getId().toString());
    }

    /**
     * Отправить уведомление о завершении комбо-брони (асинхронно, вне транзакции).
     */
    private void sendComboBookingCompletedNotificationAsync(ComboBooking booking) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCompleted(userId, externalId, booking.getId().toString());
    }

    /**
     * Преобразовать externalId в UUID.
     * externalId может быть UUID (из Auth Service) или числовым ID (из Bar Auth).
     * Для числовых ID ищет User по externalId и возвращает user.getId().
     */
    private UUID parseExternalId(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(externalId);
        } catch (IllegalArgumentException e) {
            // Не UUID — вероятно, числовой ID из Bar Auth
            // Ищем User по externalId и возвращаем его UUID
            var userOpt = userRepository.findByExternalId(externalId);
            if (userOpt.isPresent()) {
                return userOpt.get().getId();
            }
            log.warn("[PARSE_EXTERNAL_ID] User не найден для externalId: {}", externalId);
            return null;
        }
    }
}
