package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.entity.Combo;
import dev.codelad.lunchservice.entity.VenueProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ComboRepository extends JpaRepository<Combo, Long> {

    /**
     * Найти все активные (не скрытые) комбо для профиля заведения.
     */
    List<Combo> findByVenueProfileAndHiddenFalse(VenueProfile venueProfile);

    /**
     * Проверить, есть ли активные заказы для блюд в категориях комбо.
     * Ищет PENDING/APPROVED LunchBooking, содержащие блюда из категорий комбо.
     */
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END " +
            "FROM LunchBooking b " +
            "JOIN b.items i " +
            "JOIN i.dish d " +
            "JOIN d.category cat " +
            "WHERE cat.id IN (SELECT cc.id FROM Combo c JOIN c.categories cc WHERE c.id = :comboId) " +
            "AND b.status IN ('PENDING', 'APPROVED')")
    boolean existsActiveOrders(@Param("comboId") Long comboId);

    /**
     * Найти комбо по ID с блокировкой для обновления (SELECT ... FOR UPDATE).
     * Используется для предотвращения race condition при проверке daily limit.
     */
    @Query("SELECT c FROM Combo c WHERE c.id = :id")
    Combo findByIdForUpdate(@Param("id") Long id);
}
