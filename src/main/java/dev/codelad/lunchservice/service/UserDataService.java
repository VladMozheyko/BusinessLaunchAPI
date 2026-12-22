package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.entity.ComboBooking;
import dev.codelad.lunchservice.entity.LunchBooking;
import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.repository.ComboBookingRepository;
import dev.codelad.lunchservice.repository.LunchBookingRepository;
import dev.codelad.lunchservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Сервис для управления персональными данными пользователя.
 * <p>
 * Реализует требования 152-ФЗ о праве субъекта на:
 * - Получение своих персональных данных (ст. 14 ч. 3)
 * - Уничтожение персональных данных (ст. 14 ч. 5)
 * - Уточнение (обновление) персональных данных (ст. 14 ч. 3)
 * <p>
 * При удалении данных:
 * 1. Пользователь удаляется из БД
 * 2. Бронирования анонимизируются (удаляются ПИ, но сохраняются для статистики)
 * 3. Статистические данные (количество броней, no-show) сохраняются
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserDataService {

    private final UserRepository userRepository;
    private final LunchBookingRepository lunchBookingRepository;
    private final ComboBookingRepository comboBookingRepository;

    /**
     * Удалить все персональные данные пользователя.
     * <p>
     * Алгоритм удаления:
     * 1. Найти пользователя по externalId
     * 2. Найти все бронирования пользователя
     * 3. Анонимизировать бронирования (удалить ПИ)
     * 4. Удалить пользователя
     * <p>
     * @param externalId externalId пользователя из Auth-сервиса
     * @return количество анонимизированных бронирований
     * @throws ResourceNotFoundException если пользователь не найден
     */
    @Transactional
    public int deleteUserData(String externalId) {
        // 1. Найти пользователя
        User user = userRepository.findByExternalId(externalId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format("Пользователь не найден по externalId: %s", externalId)));

        UUID userId = user.getId();
        log.info("[USER_DATA_DELETION] Начало удаления ПД: userId={}, externalId={}", userId, externalId);

        // 2. Найти все бронирования пользователя
        List<LunchBooking> lunchBookings = lunchBookingRepository.findByUserId(userId);
        List<ComboBooking> comboBookings = comboBookingRepository.findByUserId(userId);

        int totalAnonymized = 0;

        // 3. Анонимизировать lunch booking
        for (LunchBooking booking : lunchBookings) {
            anonymizeLunchBooking(booking);
            lunchBookingRepository.save(booking);
            totalAnonymized++;
        }

        // 4. Анонимизировать combo booking
        for (ComboBooking booking : comboBookings) {
            anonymizeComboBooking(booking);
            comboBookingRepository.save(booking);
            totalAnonymized++;
        }

        // 5. Удалить пользователя
        userRepository.delete(user);

        log.info("[USER_DATA_DELETION] Удаление завершено: userId={}, anonymizedBookings={}",
                userId, totalAnonymized);

        return totalAnonymized;
    }

    /**
     * Анонимизировать lunch booking — удалить все персональные данные.
     * <p>
     * При анонимизации:
     * - phoneNumber → null (удаляется)
     * - noShowPhone → null (удаляется)
     * <p>
     * Статистические данные (date, time, totalGuests, status) сохраняются.
     */
    private void anonymizeLunchBooking(LunchBooking booking) {
        booking.setPhoneNumber(null);
        booking.setNoShowPhone(null);
        log.debug("[USER_DATA_DELETION] Анонимизировано lunch booking: {}", booking.getId());
    }

    /**
     * Анонимизировать combo booking — удалить все персональные данные.
     * <p>
     * При анонимизации:
     * - phoneNumber → null (удаляется)
     * - customerName → null (удаляется)
     * - comment → null (удаляется)
     * <p>
     * Статистические данные (date, time, totalGuests, status) сохраняются.
     */
    private void anonymizeComboBooking(ComboBooking booking) {
        booking.setPhoneNumber(null);
        booking.setCustomerName(null);
        booking.setComment(null);
        log.debug("[USER_DATA_DELETION] Анонимизировано combo booking: {}", booking.getId());
    }
}
