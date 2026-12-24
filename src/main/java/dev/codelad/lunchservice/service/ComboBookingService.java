package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.constant.Messages;
import dev.codelad.lunchservice.dto.request.CreateComboBookingRequest;
import dev.codelad.lunchservice.entity.Combo;
import dev.codelad.lunchservice.entity.ComboBooking;
import dev.codelad.lunchservice.entity.ComboBookingItem;
import dev.codelad.lunchservice.entity.ComboAddon;
import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.entity.VenueProfile;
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
import dev.codelad.lunchservice.service.NotificationService;
import dev.codelad.lunchservice.service.VenueSettingsService;
import dev.codelad.lunchservice.util.VenueScheduleUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис для управления бронированиями комбо-наборов.
 */
@Slf4j
@Service
public class ComboBookingService extends AbstractBookingService<ComboBooking> {

    private final ComboBookingRepository comboBookingRepository;
    private final ComboRepository comboRepository;
    private final DishRepository dishRepository;
    private final VenueProfileRepository venueProfileRepository;
    private final VenueScheduleRepository venueScheduleRepository;

    public ComboBookingService(SecurityContextHelper securityContextHelper,
                               UserRepository userRepository,
                               VenueSettingsService venueSettingsService,
                               NotificationService notificationService,
                               ComboBookingRepository comboBookingRepository,
                               ComboRepository comboRepository,
                               DishRepository dishRepository,
                               VenueProfileRepository venueProfileRepository,
                               VenueScheduleRepository venueScheduleRepository) {
        super(securityContextHelper, userRepository, venueSettingsService, notificationService);
        this.comboBookingRepository = comboBookingRepository;
        this.comboRepository = comboRepository;
        this.dishRepository = dishRepository;
        this.venueProfileRepository = venueProfileRepository;
        this.venueScheduleRepository = venueScheduleRepository;
    }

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
        sendCreatedNotification(saved, "");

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
     */
    private void validateComboDailyLimit(Long comboId, int requestedQuantity, LocalDate slotDate) {
        Combo combo = comboRepository.findByIdForUpdate(comboId);
        if (combo == null) {
            return;
        }

        Integer dailyLimit = combo.getDailyLimit();
        if (dailyLimit == null || dailyLimit == 0) {
            return;
        }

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
     * Получить все бронирования по номеру телефона.
     */
    @Transactional(readOnly = true)
    public List<ComboBooking> getBookingsByPhone(String phoneNumber) {
        List<ComboBooking> bookings = comboBookingRepository.findByPhoneNumberOrderByCreatedAtDesc(phoneNumber);
        log.info("[COMBO_BOOKINGS_BY_PHONE] Получены бронирования: {} шт.", bookings.size());
        return bookings;
    }

    /**
     * Получить все бронирования текущего пользователя.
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

    // ==================== Abstract method implementations ====================

    @Override
    protected ComboBookingStatus getStatusClass() {
        return ComboBookingStatus.PENDING;
    }

    @Override
    protected Object getBookingStatus(ComboBooking booking) {
        return booking.getStatus();
    }

    @Override
    protected void setBookingStatus(ComboBooking booking, Object status) {
        booking.setStatus(ComboBookingStatus.valueOf(status.toString()));
    }

    @Override
    protected Optional<ComboBooking> findBookingById(UUID id) {
        return comboBookingRepository.findById(id);
    }

    @Override
    protected Optional<ComboBooking> findBookingByCancelCode(String cancelCode) {
        return comboBookingRepository.findByCancelCode(cancelCode);
    }

    @Override
    protected ComboBooking saveBooking(ComboBooking booking) {
        return comboBookingRepository.save(booking);
    }

    @Override
    protected Long getVenueId(ComboBooking booking) {
        return booking.getVenueId();
    }

    @Override
    protected UUID getUserId(ComboBooking booking) {
        return booking.getUserId();
    }

    @Override
    protected Object getBookingRepository() {
        return comboBookingRepository;
    }

    @Override
    protected String getBookingVenueName(ComboBooking booking) {
        return "";
    }

    @Override
    protected void sendCreatedNotification(ComboBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCreated(userId, externalId, booking.getId().toString(),
                booking.getTotalGuests());
    }

    @Override
    protected void sendCancelledNotification(ComboBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCancelled(userId, externalId, booking.getId().toString());
    }

    @Override
    protected void sendCancelledByAdminNotification(ComboBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCancelledByAdmin(userId, externalId, booking.getId().toString());
    }

    @Override
    protected void sendApprovedNotification(ComboBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingApproved(userId, externalId, booking.getId().toString());
    }

    @Override
    protected void sendCompletedNotification(ComboBooking booking, String venueName) {
        UUID userId = securityContextHelper.getCurrentUserId();
        String externalId = securityContextHelper.getCurrentExternalId();
        notificationService.sendComboBookingCompleted(userId, externalId, booking.getId().toString());
    }

    @Override
    protected java.time.Instant calculateExpiredAt(ComboBooking booking, int graceMinutes) {
        java.time.LocalDateTime slot = java.time.LocalDateTime.of(booking.getDate(), booking.getTime());
        return slot.plusMinutes(graceMinutes).toInstant(java.time.ZoneOffset.UTC);
    }

    @Override
    protected String getPhoneNumber(ComboBooking booking) {
        return booking.getPhoneNumber();
    }

    @Override
    protected void setExpiredAt(ComboBooking booking, java.time.Instant expiredAt) {
        booking.setExpiredAt(expiredAt);
    }

    // ==================== Combo-specific methods ====================

    /**
     * Отметить бронирование как NO_SHOW (неявка).
     */
    @Transactional
    public ComboBooking markNoShow(UUID bookingId) {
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
}
