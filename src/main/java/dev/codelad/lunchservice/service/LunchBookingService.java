package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.constant.Messages;
import dev.codelad.lunchservice.dto.request.CreateLunchBookingRequest;
import dev.codelad.lunchservice.dto.response.NoShowStatsResponse;
import dev.codelad.lunchservice.entity.*;
import dev.codelad.lunchservice.enums.BookingStatus;
import dev.codelad.lunchservice.exception.BookingConflictException;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.repository.DishRepository;
import dev.codelad.lunchservice.repository.LunchBookingRepository;
import dev.codelad.lunchservice.repository.UserRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import dev.codelad.lunchservice.repository.VenueScheduleRepository;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.util.VenueScheduleUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.UUID;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LunchBookingService {

    private final LunchBookingRepository lunchBookingRepository;
    private final DishRepository dishRepository;
    private final VenueProfileRepository venueProfileRepository;
    private final VenueScheduleRepository venueScheduleRepository;
    private final SecurityContextHelper securityContextHelper;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final VenueSettingsService venueSettingsService;

    @Transactional
    public LunchBooking createLunchBooking(CreateLunchBookingRequest request) {
        // 1. Проверка существования заведения
        var venue = validateVenue(request.getVenueId());

        // 2. Проверка рабочего времени заведения на выбранную дату и время
        VenueScheduleUtils.checkVenueSchedule(
                venueScheduleRepository, venue.getId(), request.getDate(), request.getTime());

        // 3. Валидация позиций и создание сущностей
        List<LunchOrderItem> items = new ArrayList<>();
        int totalGuests = 0;
        Map<UUID, Integer> requestedPerDish = new HashMap<>();

        for (CreateLunchBookingRequest.OrderItemDto itemDto : request.getItems()) {
            LunchOrderItem item = processOrderItem(itemDto);
            items.add(item);
            totalGuests += itemDto.getQuantity();
            requestedPerDish.merge(itemDto.getDishId(), itemDto.getQuantity(), Integer::sum);
        }

        // 4. Проверка общего количества гостей
        validateTotalGuests(totalGuests);

        // 5. Проверка лимитов блюд (резерв по активным броням на дату слота)
        validateDishLimits(requestedPerDish, request.getDate());

        // 6. Создание бронирования
        LunchBooking booking = buildBooking(request, venue, items);

        LunchBooking saved = lunchBookingRepository.save(booking);
        log.info("[LUNCH_BOOKING_CREATED] Бронирование {} создано: venue={}, date={}, time={}, guests={}",
                saved.getId(), request.getVenueId(), request.getDate(), request.getTime(), totalGuests);

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingCreatedNotificationAsync(saved, venue.getName());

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
     * Обработать одну позицию заказа.
     */
    private LunchOrderItem processOrderItem(
            CreateLunchBookingRequest.OrderItemDto itemDto) {
        Dish dish = validateDish(itemDto.getDishId(), itemDto.getCategoryId());
        validateDishQuantity(dish, itemDto.getQuantity());
        validateItemQuantity(itemDto.getQuantity());

        return buildOrderItem(dish, itemDto);
    }

    /**
     * Проверить существование и принадлежность блюда категории.
     */
    private Dish validateDish(java.util.UUID dishId, Long categoryId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format(Messages.DISH_NOT_FOUND, dishId)));

        if (!dish.getCategory().getId().equals(categoryId)) {
            throw new BookingConflictException(
                    String.format(Messages.DISH_NOT_BELONGS_TO_CATEGORY, dishId, categoryId));
        }

        if (!dish.isAvailable()) {
            throw new BookingConflictException(
                    String.format(Messages.DISH_UNAVAILABLE, dish.getName()));
        }

        return dish;
    }

    /**
     * Проверить лимит количества блюда.
     */
    private void validateDishQuantity(Dish dish, int requestedQuantity) {
        if (dish.getQuantity() != null && dish.getQuantity() >= 0) {
            int remaining = dish.getQuantity();
            if (remaining < requestedQuantity) {
                throw new BookingConflictException(
                        String.format(Messages.DISH_QUANTITY_LIMIT, remaining, dish.getName()));
            }
        }
    }

    /**
     * Проверить суточный лимит блюд: уже зарезервированное количество
     * в активных бронях (PENDING/APPROVED) на дату слота + запрашиваемое
     * не должно превышать dish.quantity. Отменённые и завершённые брони
     * лимит не занимают.
     * <p>
     * ВАЖНО: Этот метод вызывается внутри @Transactional с изоляцией READ_COMMITTED,
     * но с блокировкой dish через findByIdForUpdate для предотвращения race condition.
     */
    private void validateDishLimits(Map<UUID, Integer> requestedPerDish, LocalDate slotDate) {
        for (Map.Entry<UUID, Integer> entry : requestedPerDish.entrySet()) {
            // Блокируем строку блюда для предотвращения race condition
            Dish dish = dishRepository.findByIdForUpdate(entry.getKey());
            if (dish == null || dish.getQuantity() == null || dish.getQuantity() < 0) {
                continue; // лимит не задан
            }

            int reserved = lunchBookingRepository.sumQuantityByDishIdAndDate(
                    entry.getKey(), List.of(BookingStatus.PENDING, BookingStatus.APPROVED), slotDate);

            int requested = entry.getValue();
            if (reserved + requested > dish.getQuantity()) {
                int available = Math.max(0, dish.getQuantity() - reserved);
                throw new BookingConflictException(
                        String.format(Messages.DISH_QUANTITY_LIMIT, available, dish.getName()));
            }
        }
    }

    /**
     * Проверить количество позиции.
     */
    private void validateItemQuantity(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException(Messages.QUANTITY_MUST_BE_POSITIVE);
        }
    }

    /**
     * Построить позицию заказа.
     */
    private LunchOrderItem buildOrderItem(Dish dish, CreateLunchBookingRequest.OrderItemDto itemDto) {
        return LunchOrderItem.builder()
                .dish(dish)
                .quantity(itemDto.getQuantity())
                .priceAtOrder(dish.getPrice() != null ? BigDecimal.valueOf(dish.getPrice()) : BigDecimal.ZERO)
                .dishNameAtOrder(dish.getName())
                .dishWeightAtOrder(dish.getWeight())
                .dishWeightUnitAtOrder(dish.getWeightUnit())
                .build();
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
    private LunchBooking buildBooking(
            CreateLunchBookingRequest request, VenueProfile venue, List<LunchOrderItem> items) {

        // Получаем текущий noShowCount для пользователя
        int currentNoShowCount = 0;
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID userId = parseExternalId(externalIdStr);
        var userOpt = userRepository.findByExternalId(externalIdStr);
        if (userOpt.isPresent()) {
            currentNoShowCount = userOpt.get().getNoShowCount() != null ? userOpt.get().getNoShowCount() : 0;
        }

        LunchBooking booking = LunchBooking.builder()
                .userId(userId)
                .venue(venue)
                .date(request.getDate())
                .time(request.getTime())
                .status(BookingStatus.PENDING)
                .items(items)
                .noShowCount(currentNoShowCount)
                .build();

        for (LunchOrderItem item : items) {
            item.setBooking(booking);
        }

        return booking;
    }



    /**
     * Отменить бронирование по коду отмены.
     * Пользователь может отменить в любой момент, пока заказ не выполнен.
     * @param cancelCode код отмены
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование уже отменено или выполнено
     */
    @Transactional
    public LunchBooking cancelByCode(String cancelCode) {
        var bookingOpt = lunchBookingRepository.findByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        LunchBooking booking = bookingOpt.get();
        LunchBooking cancelled = cancelBooking(booking);

        log.info("[LUNCH_BOOKING_CANCELLED] Бронирование {} отменено по коду: {}", cancelled.getId(), cancelCode);

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingCancelledNotificationAsync(cancelled, cancelled.getVenue().getName());

        return cancelled;
    }

    /**
     * Отменить бронирование по коду и номеру телефона.
     * Для незарегистрированных пользователей.
     * @param cancelCode код отмены
     * @param phoneNumber номер телефона
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено или номер не совпадает
     * @throws BookingConflictException если бронирование уже отменено или выполнено
     */
    @Transactional
    public LunchBooking cancelByCodeAndPhone(String cancelCode, String phoneNumber) {
        var bookingOpt = lunchBookingRepository.findByCancelCode(cancelCode);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND, cancelCode));
        }

        LunchBooking booking = bookingOpt.get();

        // Проверка совпадения номера телефона
        if (booking.getPhoneNumber() == null || !booking.getPhoneNumber().equals(phoneNumber)) {
            throw new ResourceNotFoundException(
                    String.format(Messages.CANCEL_BOOKING_NOT_FOUND_OR_PHONE_MISMATCH, cancelCode));
        }

        LunchBooking cancelled = cancelBooking(booking);

        log.info("[LUNCH_BOOKING_CANCELLED] Бронирование {} отменено по коду и телефону: {}", cancelled.getId(), cancelCode);

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingCancelledNotificationAsync(cancelled, cancelled.getVenue().getName());

        return cancelled;
    }

    /**
     * Подтвердить бронирование (PENDING → APPROVED).
     * Только для BAR/BREW OWNER, GLOBAL_ADMIN, LOCATION_MANAGER.
     * @param bookingId ID бронирования
     * @return подтверждённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе PENDING
     */
    @Transactional
    public LunchBooking approveBooking(java.util.UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingConflictException(
                    String.format(Messages.APPROVE_PENDING_ONLY, booking.getStatus()));
        }

        booking.setStatus(BookingStatus.APPROVED);
        // Устанавливаем время истечения: время слота + grace period заведения
        booking.setExpiredAt(calculateExpiredAt(booking));
        LunchBooking approved = lunchBookingRepository.save(booking);

        log.info("[LUNCH_BOOKING_APPROVED] Бронирование {} подтверждено: venue={}, date={}, time={}",
                approved.getId(), approved.getVenue().getId(), approved.getDate(), approved.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingApprovedNotificationAsync(approved, approved.getVenue().getName());

        return approved;
    }

    /**
     * Рассчитать время истечения брони: время слота на дату слота
     * + noShowGracePeriodMinutes заведения (по умолчанию 20 минут).
     */
    private Instant calculateExpiredAt(LunchBooking booking) {
        int graceMinutes = venueSettingsService.getNoShowGracePeriodMinutes(booking.getVenue().getVenueId());
        LocalDateTime slot = LocalDateTime.of(booking.getDate(), booking.getTime());
        return slot.plusMinutes(graceMinutes).toInstant(ZoneOffset.UTC);
    }

    /**
     * Выполнить бронирование (APPROVED → COMPLETED).
     * Только для BAR/BREW OWNER, GLOBAL_ADMIN, LOCATION_MANAGER.
     * @param bookingId ID бронирования
     * @return выполненное бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе APPROVED
     */
    @Transactional
    public LunchBooking completeBooking(java.util.UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        if (booking.getStatus() != BookingStatus.APPROVED) {
            throw new BookingConflictException(
                    String.format(Messages.COMPLETE_APPROVED_ONLY, booking.getStatus()));
        }

        booking.setStatus(BookingStatus.COMPLETED);
        LunchBooking completed = lunchBookingRepository.save(booking);

        log.info("[LUNCH_BOOKING_COMPLETED] Бронирование {} выполнено: venue={}, time={}",
                completed.getId(), completed.getVenue().getId(), completed.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingCompletedNotificationAsync(completed, completed.getVenue().getName());

        return completed;
    }

    /**
     * Отменить бронирование админом (PENDING или APPROVED → CANCELLED).
     * Только для BAR/BREW OWNER, GLOBAL_ADMIN, LOCATION_MANAGER.
     * @param bookingId ID бронирования
     * @return отменённое бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     * @throws BookingConflictException если бронирование не в статусе PENDING или APPROVED
     */
    @Transactional
    public LunchBooking cancelByAdmin(java.util.UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.APPROVED) {
            throw new BookingConflictException(
                    String.format(Messages.CANCEL_PENDING_OR_APPROVED_ONLY, booking.getStatus()));
        }

        LunchBooking cancelled = cancelBooking(booking);

        log.info("[LUNCH_BOOKING_CANCELLED_BY_ADMIN] Бронирование {} отменено админом: venue={}, time={}",
                cancelled.getId(), cancelled.getVenue().getId(), cancelled.getTime());

        // Отправляем push-уведомление (вне основной транзакции)
        sendBookingCancelledByAdminNotificationAsync(cancelled, cancelled.getVenue().getName());

        return cancelled;
    }

    /**
     * Получить все бронирования текущего пользователя.
     * @return список всех бронирований текущего пользователя
     */
    @Transactional(readOnly = true)
    public List<LunchBooking> getUserBookings() {
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID userId = parseExternalId(externalIdStr);
        List<LunchBooking> bookings = lunchBookingRepository.findByUserIdWithVenueAndItemsOrderByCreatedAtDesc(userId);
        log.info("[USER_BOOKINGS] Получены бронирования для пользователя {}: {} шт.",
                externalIdStr, bookings.size());
        return bookings;
    }

    /**
     * Получить бронирование по ID с проверкой прав доступа.
     * Для пользователя - только свои бронирования.
     * Для админа - любые бронирования.
     * @param bookingId ID бронирования
     * @return бронирование
     * @throws ResourceNotFoundException если бронирование не найдено
     */
    @Transactional(readOnly = true)
    public LunchBooking getBookingById(java.util.UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findByIdWithVenueAndItems(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        // Проверка: пользователь может видеть только свои бронирования
        boolean isAdmin = securityContextHelper.isAdmin() || securityContextHelper.isOwner();
        UUID currentUserId = parseExternalId(securityContextHelper.getCurrentExternalId());

        if (!isAdmin && !booking.getUserId().equals(currentUserId)) {
            throw new BookingConflictException(Messages.ACCESS_DENIED);
        }

        return booking;
    }

    /**
     * Отменить бронирование: проверить статус и установить CANCELLED.
     * Бросает BookingConflictException если уже отменено или выполнено.
     */
    private LunchBooking cancelBooking(LunchBooking booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_CANCELLED, booking.getId()));
        }
        if (booking.getStatus() == BookingStatus.COMPLETED) {
            throw new BookingConflictException(
                    String.format(Messages.BOOKING_COMPLETED, booking.getId()));
        }
        booking.setStatus(BookingStatus.CANCELLED);
        return lunchBookingRepository.save(booking);
    }

    /**
     * Отметить бронирование как NO_SHOW (неявка).
     * Только для администраторов.
     * @param bookingId ID бронирования
     * @return отмеченное бронирование
     */
    @Transactional
    public LunchBooking markNoShow(java.util.UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findById(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        if (booking.getStatus() == BookingStatus.COMPLETED || booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingConflictException(
                    String.format(Messages.NO_SHOW_NOT_ALLOWED_FOR_STATUS, booking.getStatus()));
        }

        booking.setStatus(BookingStatus.NO_SHOW);

        // Increment noShowCount для пользователя
        if (booking.getUserId() != null) {
            var userOpt = userRepository.findByExternalId(booking.getUserId().toString());
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                user.setNoShowCount((user.getNoShowCount() != null ? user.getNoShowCount() : 0) + 1);
                userRepository.save(user);
            }
        }

        LunchBooking marked = lunchBookingRepository.save(booking);
        log.info("[BOOKING_NO_SHOW] Бронирование {} отмечено как неявка", bookingId);

        return marked;
    }

    // ==================== Статистика неявок ====================

    /**
     * Получить статистику неявок пользователя.
     * Возвращает:
     * - Общее количество неявок (из User.noShowCount)
     * - Список всех бронирований со статусом NO_SHOW
     * <p>
     * Только для администраторов.
     *
     * @param userId UUID пользователя
     * @return статистика неявок
     * @throws ResourceNotFoundException если пользователь не найден
     */
    @Transactional(readOnly = true)
    public NoShowStatsResponse getNoShowStats(UUID userId) {
        // 1. Найти пользователя
        var userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format("Пользователь не найден: %s", userId));
        }
        User user = userOpt.get();

        // 2. Найти все NO_SHOW бронирования с EAGER loading venue
        List<LunchBooking> noShowBookings = lunchBookingRepository.findByUserIdAndNoShow(userId);

        // 3. Преобразовать в response
        List<NoShowStatsResponse.LunchBookingNoShowResponse> noShowResponses = noShowBookings.stream()
                .map(NoShowStatsResponse.LunchBookingNoShowResponse::from)
                .toList();

        log.info("[NO_SHOW_STATS] Получена статистика для пользователя {}: noShowCount={}",
                userId, user.getNoShowCount());

        return NoShowStatsResponse.from(user, noShowResponses);
    }

    // ==================== Методы для отправки уведомлений ====================

    /**
     * Отправить уведомление о создании брони (асинхронно, вне транзакции).
     */
    private void sendBookingCreatedNotificationAsync(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCreated(userId, externalId, venueName,
                booking.getId().toString(), booking.getTotalGuests());
    }

    /**
     * Отправить уведомление об отмене брони (асинхронно, вне транзакции).
     */
    private void sendBookingCancelledNotificationAsync(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCancelled(userId, externalId, venueName, booking.getId().toString());
    }

    /**
     * Отправить уведомление об отмене брони админом (асинхронно, вне транзакции).
     */
    private void sendBookingCancelledByAdminNotificationAsync(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCancelledByAdmin(userId, externalId, venueName, booking.getId().toString());
    }

    /**
     * Отправить уведомление об одобрении брони (асинхронно, вне транзакции).
     */
    private void sendBookingApprovedNotificationAsync(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingApproved(userId, externalId, venueName, booking.getId().toString());
    }

    /**
     * Отправить уведомление о завершении брони (асинхронно, вне транзакции).
     */
    private void sendBookingCompletedNotificationAsync(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCompleted(userId, externalId, venueName, booking.getId().toString());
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
