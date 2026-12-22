package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.entity.ComboBooking;
import dev.codelad.lunchservice.enums.ComboBookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository для работы с бронированиями комбо.
 */
@Repository
public interface ComboBookingRepository extends JpaRepository<ComboBooking, UUID> {

    /**
     * Найти бронирование по коду отмены.
     */
    Optional<ComboBooking> findByCancelCode(String cancelCode);

    /**
     * Найти все бронирования по номеру телефона.
     */
    List<ComboBooking> findByPhoneNumberOrderByCreatedAtDesc(String phoneNumber);

    /**
     * Найти все бронирования пользователя по userUuid из Auth Service.
     */
    List<ComboBooking> findByUserIdOrderByCreatedAtDesc(UUID userId);

    /**
     * Найти все бронирования пользователя по userId.
     * Используется для удаления/анонимизации данных пользователя (152-ФЗ).
     */
    List<ComboBooking> findByUserId(@Param("userId") UUID userId);

    /**
     * Суммарное количество гостей в активных бронях с данным комбо на дату слота.
     * Используется для проверки дневного лимита комбо.
     */
    @Query("SELECT COALESCE(SUM(i.quantity), 0) FROM ComboBooking b " +
            "JOIN b.items i " +
            "WHERE i.comboId = :comboId " +
            "AND b.status IN :statuses " +
            "AND b.date = :slotDate")
    int sumTotalGuestsByComboIdAndDate(@Param("comboId") Long comboId,
                                       @Param("statuses") List<ComboBookingStatus> statuses,
                                       @Param("slotDate") LocalDate slotDate);

    /**
     * Найти все просроченные APPROVED бронирования для scheduled task.
     */
    @Query("SELECT b FROM ComboBooking b WHERE b.status = 'APPROVED' AND b.expiredAt < :now")
    List<ComboBooking> findExpiredApprovedBookings(@Param("now") Instant now);
}
