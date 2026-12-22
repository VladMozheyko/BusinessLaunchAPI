package dev.codelad.lunchservice.task;

import dev.codelad.lunchservice.entity.ComboBooking;
import dev.codelad.lunchservice.entity.LunchBooking;
import dev.codelad.lunchservice.enums.BookingStatus;
import dev.codelad.lunchservice.enums.ComboBookingStatus;
import dev.codelad.lunchservice.repository.ComboBookingRepository;
import dev.codelad.lunchservice.repository.LunchBookingRepository;
import dev.codelad.lunchservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Scheduled task для автоматической обработки просроченных бронирований.
 * Запускается каждую минуту.
 * <p>
 * Логика:
 * 1. Найти все APPROVED бронирования, у которых expiredAt < now()
 * 2. Истечение рассчитано на момент approve: время слота + grace period заведения,
 *    поэтому отдельной проверки grace period здесь не требуется
 * 3. Если срок истёк → перевести в NO_SHOW
 * 4. Increment noShowCount для пользователя
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCleanupTask {

    private final LunchBookingRepository lunchBookingRepository;
    private final ComboBookingRepository comboBookingRepository;
    private final UserRepository userRepository;

    /**
     * Запускать каждые 2 минуты (с задержкой 30 сек после старта).
     * Увеличенный интервал предотвращает параллельные запуски при больших объёмах данных.
     */
    @Scheduled(fixedRate = 120000, initialDelay = 30000)
    @Transactional
    public void checkExpiredBookings() {
        Instant now = Instant.now();
        log.debug("[BOOKING_CLEANUP] Запуск проверки просроченных бронирований");

        checkExpiredLunchBookings(now);
        checkExpiredComboBookings(now);
    }

    private void checkExpiredLunchBookings(Instant now) {
        try {
            List<LunchBooking> expiredBookings = lunchBookingRepository.findExpiredApprovedBookings(now);

            if (expiredBookings.isEmpty()) {
                return;
            }

            log.info("[BOOKING_CLEANUP] Найдено {} просроченных lunch booking(s)", expiredBookings.size());

            for (LunchBooking booking : expiredBookings) {
                booking.setStatus(BookingStatus.NO_SHOW);
                incrementNoShowCount(booking.getUserId());
                lunchBookingRepository.save(booking);
                log.info("[BOOKING_NO_SHOW] Бронирование {} отмечено как NO_SHOW (venue={})",
                        booking.getId(), booking.getVenue().getVenueId());
            }
        } catch (Exception e) {
            log.error("[BOOKING_CLEANUP_ERROR] Ошибка при обработке просроченных lunch booking: {}", e.getMessage(), e);
        }
    }

    private void checkExpiredComboBookings(Instant now) {
        try {
            List<ComboBooking> expiredBookings = comboBookingRepository.findExpiredApprovedBookings(now);

            if (expiredBookings.isEmpty()) {
                return;
            }

            log.info("[BOOKING_CLEANUP] Найдено {} просроченных combo booking(s)", expiredBookings.size());

            for (ComboBooking booking : expiredBookings) {
                booking.setStatus(ComboBookingStatus.NO_SHOW);
                incrementNoShowCount(booking.getUserId());
                comboBookingRepository.save(booking);
                log.info("[BOOKING_NO_SHOW] Combo бронирование {} отмечено как NO_SHOW (venue={})",
                        booking.getId(), booking.getVenueId());
            }
        } catch (Exception e) {
            log.error("[BOOKING_CLEANUP_ERROR] Ошибка при обработке просроченных combo booking: {}", e.getMessage(), e);
        }
    }

    /**
     * Увеличить счётчик неявок пользователя (если бронь привязана к пользователю).
     */
    private void incrementNoShowCount(UUID userId) {
        if (userId == null) {
            return;
        }
        userRepository.findByExternalId(userId.toString()).ifPresent(user -> {
            user.setNoShowCount((user.getNoShowCount() != null ? user.getNoShowCount() : 0) + 1);
            userRepository.save(user);
        });
    }

    /**
     * Ручное восстановление бронирования из NO_SHOW в APPROVED.
     * Вызывается менеджером, когда пользователь пришёл, но scheduler уже пометил как NO_SHOW.
     */
    @Transactional
    public LunchBooking restoreLunchBookingFromNoShow(UUID bookingId) {
        LunchBooking booking = lunchBookingRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Бронирование не найдено: " + bookingId));

        if (booking.getStatus() != BookingStatus.NO_SHOW) {
            throw new IllegalStateException("Бронирование не в статусе NO_SHOW: " + booking.getStatus());
        }

        booking.setStatus(BookingStatus.APPROVED);
        lunchBookingRepository.save(booking);

        log.info("[BOOKING_RESTORE] Бронирование {} восстановлено из NO_SHOW в APPROVED", bookingId);
        return booking;
    }

    /**
     * Ручное восстановление combo бронирования из NO_SHOW в APPROVED.
     */
    @Transactional
    public ComboBooking restoreComboBookingFromNoShow(UUID bookingId) {
        ComboBooking booking = comboBookingRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Combo бронирование не найдено: " + bookingId));

        if (booking.getStatus() != ComboBookingStatus.NO_SHOW) {
            throw new IllegalStateException("Combo бронирование не в статусе NO_SHOW: " + booking.getStatus());
        }

        booking.setStatus(ComboBookingStatus.APPROVED);
        comboBookingRepository.save(booking);

        log.info("[BOOKING_RESTORE] Combo бронирование {} восстановлено из NO_SHOW в APPROVED", bookingId);
        return booking;
    }
}
