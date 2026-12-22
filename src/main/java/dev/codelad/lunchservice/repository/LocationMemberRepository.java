package dev.codelad.lunchservice.repository;

import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.enums.RoleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Репозиторий для location_members.
 * Все методы работают с venueId (заведение), а не с бронями.
 * Manager/Employee привязывается к заведению и видится на всех бронях заведения.
 */
@Repository
public interface LocationMemberRepository extends JpaRepository<LocationMember, Long> {

    /** Найти все назначения для заведения (venue) */
    List<LocationMember> findByVenueId(Long venueId);

    /** Найти все заведения, где пользователь является участником */
    List<LocationMember> findByUserId(UUID userId);

    /** Проверить, является ли пользователь участником заведения (любой ролью) */
    boolean existsByVenueIdAndUserId(Long venueId, UUID userId);

    /** Найти назначение по заведению и пользователю */
    Optional<LocationMember> findByVenueIdAndUserId(Long venueId, UUID userId);

    /** Проверить, является ли пользователь Manager заведения */
    boolean existsByVenueIdAndUserIdAndRoleType(Long venueId, UUID userId, RoleType roleType);

    /** Удалить участника заведения по роли */
    void deleteByVenueIdAndRoleType(Long venueId, RoleType roleType);

    /** Получить список venueId для пользователя */
    @Query("SELECT lm.venueId FROM LocationMember lm WHERE lm.userId = :userId")
    List<Long> findVenueIdsByUserId(@Param("userId") UUID userId);
}
