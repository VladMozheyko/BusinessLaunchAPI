package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.constant.Messages;
import dev.codelad.lunchservice.dto.request.CreateLunchBookingRequest;
import dev.codelad.lunchservice.dto.response.NoShowStatsResponse;
import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.entity.LunchBooking;
import dev.codelad.lunchservice.entity.LunchOrderItem;
import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.entity.VenueProfile;
import dev.codelad.lunchservice.enums.BookingStatus;
import dev.codelad.lunchservice.exception.BookingConflictException;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.repository.DishRepository;
import dev.codelad.lunchservice.repository.LunchBookingRepository;
import dev.codelad.lunchservice.repository.UserRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import dev.codelad.lunchservice.repository.VenueScheduleRepository;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.NotificationService;
import dev.codelad.lunchservice.service.VenueSettingsService;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис для управления бронированиями бизнес-ланчей.
 */
@Slf4j
@Service
public class LunchBookingService extends AbstractBookingService<LunchBooking> {

    private final LunchBookingRepository lunchBookingRepository;
    private final DishRepository dishRepository;
    private final VenueProfileRepository venueProfileRepository;
    private final VenueScheduleRepository venueScheduleRepository;

    public LunchBookingService(SecurityContextHelper securityContextHelper,
                               UserRepository userRepository,
                               VenueSettingsService venueSettingsService,
                               NotificationService notificationService,
                               LunchBookingRepository lunchBookingRepository,
                               DishRepository dishRepository,
                               VenueProfileRepository venueProfileRepository,
                               VenueScheduleRepository venueScheduleRepository) {
        super(securityContextHelper, userRepository, venueSettingsService, notificationService);
        this.lunchBookingRepository = lunchBookingRepository;
        this.dishRepository = dishRepository;
        this.venueProfileRepository = venueProfileRepository;
        this.venueScheduleRepository = venueScheduleRepository;
    }

    /**
     * Создать бронирование бизнес-ланча.
     */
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
        sendCreatedNotification(saved, venue.getName());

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
    private Dish validateDish(UUID dishId, Long categoryId) {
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
     * Суточный лимит блюд: уже зарезервированное количество
     * в активных бронях (PENDING/APPROVED) на дату слота + запрашиваемое
     * не должно превышать dish.quantity. Отменённые и завершённые брони
     * лимит не занимают.
     */
    private void validateDishLimits(Map<UUID, Integer> requestedPerDish, LocalDate slotDate) {
        for (Map.Entry<UUID, Integer> entry : requestedPerDish.entrySet()) {
            Dish dish = dishRepository.findByIdForUpdate(entry.getKey());
            if (dish == null || dish.getQuantity() == null || dish.getQuantity() < 0) {
                continue;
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

        int currentNoShowCount = 0;
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        var userOpt = userRepository.findByExternalId(externalIdStr);
        if (userOpt.isPresent()) {
            currentNoShowCount = userOpt.get().getNoShowCount() != null ? userOpt.get().getNoShowCount() : 0;
        }

        LunchBooking booking = LunchBooking.builder()
                .userId(parseExternalId(externalIdStr))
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
     * Получить все бронирования текущего пользователя.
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
     */
    @Transactional(readOnly = true)
    public LunchBooking getBookingById(UUID bookingId) {
        var bookingOpt = lunchBookingRepository.findByIdWithVenueAndItems(bookingId);

        if (bookingOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format(Messages.BOOKING_NOT_FOUND, bookingId));
        }

        LunchBooking booking = bookingOpt.get();

        boolean isAdmin = securityContextHelper.isAdmin() || securityContextHelper.isOwner();
        UUID currentUserId = parseExternalId(securityContextHelper.getCurrentExternalId());

        if (!isAdmin && !booking.getUserId().equals(currentUserId)) {
            throw new BookingConflictException(Messages.ACCESS_DENIED);
        }

        return booking;
    }

    /**
     * Получить статистику неявок пользователя.
     */
    @Transactional(readOnly = true)
    public NoShowStatsResponse getNoShowStats(UUID userId) {
        var userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                    String.format("Пользователь не найден: %s", userId));
        }
        User user = userOpt.get();

        List<LunchBooking> noShowBookings = lunchBookingRepository.findByUserIdAndNoShow(userId);

        List<NoShowStatsResponse.LunchBookingNoShowResponse> noShowResponses = noShowBookings.stream()
                .map(NoShowStatsResponse.LunchBookingNoShowResponse::from)
                .toList();

        log.info("[NO_SHOW_STATS] Получена статистика для пользователя {}: noShowCount={}",
                userId, user.getNoShowCount());

        return NoShowStatsResponse.from(user, noShowResponses);
    }

    // ==================== Abstract method implementations ====================

    @Override
    protected BookingStatus getStatusClass() {
        return BookingStatus.PENDING;
    }

    @Override
    protected Object getBookingStatus(LunchBooking booking) {
        return booking.getStatus();
    }

    @Override
    protected void setBookingStatus(LunchBooking booking, Object status) {
        booking.setStatus(BookingStatus.valueOf(status.toString()));
    }

    @Override
    protected Optional<LunchBooking> findBookingById(UUID id) {
        return lunchBookingRepository.findById(id);
    }

    @Override
    protected Optional<LunchBooking> findBookingByCancelCode(String cancelCode) {
        return lunchBookingRepository.findByCancelCode(cancelCode);
    }

    @Override
    protected LunchBooking saveBooking(LunchBooking booking) {
        return lunchBookingRepository.save(booking);
    }

    @Override
    protected Long getVenueId(LunchBooking booking) {
        return booking.getVenue().getVenueId();
    }

    @Override
    protected UUID getUserId(LunchBooking booking) {
        return booking.getUserId();
    }

    @Override
    protected Object getBookingRepository() {
        return lunchBookingRepository;
    }

    @Override
    protected String getBookingVenueName(LunchBooking booking) {
        return booking.getVenue().getName();
    }

    @Override
    protected void sendCreatedNotification(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCreated(userId, externalId, venueName,
                booking.getId().toString(), booking.getTotalGuests());
    }

    @Override
    protected void sendCancelledNotification(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCancelled(userId, externalId, venueName, booking.getId().toString());
    }

    @Override
    protected void sendCancelledByAdminNotification(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCancelledByAdmin(userId, externalId, venueName, booking.getId().toString());
    }

    @Override
    protected void sendApprovedNotification(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingApproved(userId, externalId, venueName, booking.getId().toString());
    }

    @Override
    protected void sendCompletedNotification(LunchBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendBookingCompleted(userId, externalId, venueName, booking.getId().toString());
    }

    @Override
    protected Instant calculateExpiredAt(LunchBooking booking, int graceMinutes) {
        LocalDateTime slot = LocalDateTime.of(booking.getDate(), booking.getTime());
        return slot.plusMinutes(graceMinutes).toInstant(ZoneOffset.UTC);
    }

    @Override
    protected String getPhoneNumber(LunchBooking booking) {
        return booking.getPhoneNumber();
    }

    @Override
    protected void setExpiredAt(LunchBooking booking, Instant expiredAt) {
        booking.setExpiredAt(expiredAt);
    }
}
