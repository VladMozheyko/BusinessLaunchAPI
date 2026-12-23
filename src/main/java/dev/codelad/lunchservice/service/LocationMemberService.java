package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.enums.RoleType;
import dev.codelad.lunchservice.exception.ForbiddenAccessException;
import dev.codelad.lunchservice.repository.LocationMemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Сервис для управления участниками заведений (LocationMember).
 * <p>
 * Manager/Employee привязывается к заведению (venue), а не к конкретной броне.
 * Manager/Employee имеет доступ ко ВСЕМ броням этого заведения.
 * <p>
 * Иерархия назначений:
 * - GLOBAL_ADMIN → может назначить Manager и Employee
 * - BAR/BREW_OWNER → может назначить Manager и Employee (своего заведения)
 * - LOCATION_MANAGER → может назначить Employee (своего заведения)
 * - EMPLOYEE → не может назначать
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocationMemberService {

    private final LocationMemberRepository locationMemberRepository;

    /**
     * Назначить пользователя на заведение с указанной ролью.
     *
     * @param venueId ID заведения
     * @param userId UUID пользователя из Auth Service
     * @param roleType тип роли
     * @param assignerId UUID назначателя
     * @return созданный LocationMember
     */
    public LocationMember assign(Long venueId, UUID userId, RoleType roleType, UUID assignerId) {
        log.info("[LOCATION_MEMBER] Назначение: venueId={}, userId={}, roleType={}", venueId, userId, roleType);

        if (locationMemberRepository.existsByVenueIdAndUserId(venueId, userId)) {
            throw new ForbiddenAccessException("Пользователь уже назначен на это заведение");
        }

        LocationMember member = LocationMember.builder()
                .venueId(venueId)
                .userId(userId)
                .roleType(roleType)
                .assignedBy(assignerId)
                .assignedAt(Instant.now())
                .build();

        locationMemberRepository.save(member);
        log.info("[LOCATION_MEMBER] Участник назначен: userId={}, venueId={}, roleType={}", userId, venueId, roleType);
        return member;
    }

    /**
     * Назначить Manager на заведение.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER.
     */
    @Transactional
    public LocationMember assignManager(Long venueId, UUID userId, UUID assignerId) {
        return assign(venueId, userId, RoleType.MANAGER, assignerId);
    }

    /**
     * Назначить Employee на заведение.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER, LOCATION_MANAGER.
     */
    @Transactional
    public LocationMember assignEmployee(Long venueId, UUID userId, UUID assignerId) {
        return assign(venueId, userId, RoleType.EMPLOYEE, assignerId);
    }

    /**
     * Снять пользователя с заведения (любую роль).
     */
    @Transactional
    public void remove(Long venueId, UUID userId) {
        log.info("[LOCATION_MEMBER] Снятие: venueId={}, userId={}", venueId, userId);

        LocationMember member = locationMemberRepository
                .findByVenueIdAndUserId(venueId, userId)
                .orElseThrow(() -> new ForbiddenAccessException("Пользователь не назначен на это заведение"));

        locationMemberRepository.delete(member);
        log.info("[LOCATION_MEMBER] Участник снят: userId={}, venueId={}", userId, venueId);
    }

    /**
     * Снять менеджера с заведения.
     */
    @Transactional
    public void removeManager(Long venueId) {
        log.info("[LOCATION_MEMBER] Снятие менеджера: venueId={}", venueId);
        locationMemberRepository.deleteByVenueIdAndRoleType(venueId, RoleType.MANAGER);
    }

    /**
     * Снять сотрудника с заведения.
     */
    @Transactional
    public void removeEmployee(Long venueId) {
        log.info("[LOCATION_MEMBER] Снятие сотрудника: venueId={}", venueId);
        locationMemberRepository.deleteByVenueIdAndRoleType(venueId, RoleType.EMPLOYEE);
    }

    /**
     * Получить список участников заведения.
     */
    public List<LocationMember> findByVenueId(Long venueId) {
        return locationMemberRepository.findByVenueId(venueId);
    }

    /**
     * Проверить, является ли пользователь участником заведения (любой ролью).
     */
    public boolean isLocationMember(Long venueId, UUID userId) {
        return locationMemberRepository.existsByVenueIdAndUserId(venueId, userId);
    }

    /**
     * Проверить, является ли пользователь Manager заведения.
     */
    public boolean isLocationManager(Long venueId, UUID userId) {
        return locationMemberRepository.existsByVenueIdAndUserIdAndRoleType(venueId, userId, RoleType.MANAGER);
    }

    /**
     * Проверить, является ли пользователь Employee заведения.
     */
    public boolean isLocationEmployee(Long venueId, UUID userId) {
        return locationMemberRepository.existsByVenueIdAndUserIdAndRoleType(venueId, userId, RoleType.EMPLOYEE);
    }

    /**
     * Проверить, является ли пользователь Manager или Employee заведения.
     */
    public boolean isLocationMember(Long venueId, UUID userId, RoleType roleType) {
        return locationMemberRepository.existsByVenueIdAndUserIdAndRoleType(venueId, userId, roleType);
    }

    /**
     * Получить список venueId, где пользователь является участником.
     */
    public List<Long> findVenueIdsByUserId(UUID userId) {
        return locationMemberRepository.findVenueIdsByUserId(userId);
    }
}
