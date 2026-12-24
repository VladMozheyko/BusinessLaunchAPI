package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.entity.VenueProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DishRepository extends JpaRepository<Dish, UUID> {

    /**
     * Проверить, существует ли блюдо с указанным названием в категории.
     */
    boolean existsByNameAndCategoryId(String name, Long categoryId);

    /**
     * Найти все активные блюда для заведения (через категории).
     */
    @Query("SELECT d FROM Dish d WHERE d.category.venueProfile = :venueProfile AND d.active = true")
    List<Dish> findByVenueProfileActive(@Param("venueProfile") VenueProfile venueProfile);

    /**
     * Найти все активные блюда для категории (с фильтром по active).
     */
    @Query("SELECT d FROM Dish d WHERE d.category.id = :categoryId AND d.active = true")
    List<Dish> findByCategoryIdActive(@Param("categoryId") Long categoryId);

    /**
     * Найти все блюда для заведения с EAGER loading категории.
     * Используется для синхронизации Food Service для конкретного venue.
     */
    @Query("SELECT DISTINCT d FROM Dish d " +
           "LEFT JOIN FETCH d.category " +
           "WHERE d.category.venueProfile.venueId = :venueId")
    List<Dish> findByVenueIdWithCategory(@Param("venueId") Long venueId);

    /**
     * Найти блюдо по ID с блокировкой для обновления (SELECT ... FOR UPDATE).
     * Используется для предотвращения race condition при проверке лимитов.
     */
    @Query("SELECT d FROM Dish d WHERE d.id = :id")
    Dish findByIdForUpdate(@Param("id") UUID id);
}
