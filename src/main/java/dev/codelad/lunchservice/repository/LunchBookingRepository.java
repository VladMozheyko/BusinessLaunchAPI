package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.entity.LunchBooking;
import dev.codelad.lunchservice.enums.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LunchBookingRepository extends JpaRepository<LunchBooking, UUID> {

    /**
     * Найти бронирование по коду отмены.
     */
    Optional<LunchBooking> findByCancelCode(String cancelCode);

    /**
     * Найти все бронирования пользователя, отсортированные по дате создания (новые первые).
     * EAGER loading venue и items для предотвращения LazyInitializationException.
     */
    @Query("SELECT DISTINCT b FROM LunchBooking b " +
           "LEFT JOIN FETCH b.venue " +
           "LEFT JOIN FETCH b.items i " +
           "LEFT JOIN FETCH i.dish " +
           "WHERE b.userId = :userId " +
           "ORDER BY b.createdAt DESC")
    List<LunchBooking> findByUserIdWithVenueAndItemsOrderByCreatedAtDesc(@Param("userId") UUID userId);

    /**
     * Суммарное зарезервированное количество позиций блюда в активных бронях на дату слота.
     * Используется для проверки лимита dish.quantity.
     */
    @Query("SELECT COALESCE(SUM(i.quantity), 0) FROM LunchBooking b JOIN b.items i " +
           "WHERE i.dish.id = :dishId " +
           "AND b.status IN :statuses " +
           "AND b.date = :slotDate")
    int sumQuantityByDishIdAndDate(
            @Param("dishId") UUID dishId,
            @Param("statuses") List<BookingStatus> statuses,
            @Param("slotDate") LocalDate slotDate
    );

    /**
     * Проверить, есть ли активные заказы с данным блюдом.
     * Активные статусы: PENDING (на подтверждении), APPROVED (одобрен).
     */
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END FROM LunchBooking b JOIN b.items i " +
           "WHERE i.dish.id = :dishId " +
           "AND b.status IN ('PENDING', 'APPROVED')")
    boolean existsByDishIdAndActiveOrders(@Param("dishId") UUID dishId);

    /**
     * Найти все NO_SHOW бронирования для пользователя.
     */
    @Query("SELECT b FROM LunchBooking b WHERE b.status = 'NO_SHOW' AND b.userId = :userId")
    List<LunchBooking> findByUserIdAndNoShow(@Param("userId") UUID userId);

    /**
     * Найти все NO_SHOW бронирования для телефона.
     */
    @Query("SELECT b FROM LunchBooking b WHERE b.status = 'NO_SHOW' AND b.phoneNumber = :phone")
    List<LunchBooking> findByPhoneAndNoShow(@Param("phone") String phone);

    /**
     * Найти все просроченные APPROVED бронирования для scheduled task.
     * LIMIT 100 для предотвращения перегрузки при больших объёмах данных.
     */
    @Query("SELECT b FROM LunchBooking b WHERE b.status = 'APPROVED' AND b.expiredAt < :now ORDER BY b.expiredAt ASC")
    List<LunchBooking> findExpiredApprovedBookings(@Param("now") Instant now);

    /**
     * Найти бронирование по ID с EAGER loading venue и items.
     * Для предотвращения LazyInitializationException при сериализации.
     */
    @Query("SELECT DISTINCT b FROM LunchBooking b " +
           "LEFT JOIN FETCH b.venue " +
           "LEFT JOIN FETCH b.items i " +
           "LEFT JOIN FETCH i.dish " +
           "WHERE b.id = :id")
    Optional<LunchBooking> findByIdWithVenueAndItems(@Param("id") UUID id);

    /**
     * Найти все бронирования пользователя по userId.
     * Используется для удаления/анонимизации данных пользователя (152-ФЗ).
     */
    List<LunchBooking> findByUserId(@Param("userId") UUID userId);
}
