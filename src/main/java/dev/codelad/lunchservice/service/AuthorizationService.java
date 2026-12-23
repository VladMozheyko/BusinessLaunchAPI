package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.security.AuthenticatedUser;
import dev.codelad.lunchservice.enums.RoleType;
import dev.codelad.lunchservice.exception.ForbiddenAccessException;
import dev.codelad.lunchservice.security.Role;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Единый сервис для проверки прав доступа.
 * Объединяет проверки по ролям (Role enum) и по назначениям (LocationMember).
 * <p>
 * Иерархия доступа:
 * 1. GLOBAL_ADMIN — полный доступ ко всему
 * 2. BAR/BREW_OWNER — доступ к своему venueId
 * 3. LOCATION_MANAGER — доступ к назначенному venueId + может назначать Employee
 * 4. EMPLOYEE — доступ к назначенному venueId
 * 5. USER — базовый доступ (создание броней)
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthorizationService {

    private final SecurityContextHelper securityContextHelper;
    private final LocationMemberService locationMemberService;

    // ==================== ROLE CHECKS ====================

    /**
     * Проверить, что текущий пользователь GLOBAL_ADMIN.
     */
    public boolean isAdmin() {
        return securityContextHelper.hasRole(Role.ROLE_GLOBAL_ADMIN);
    }

    /**
     * Проверить, что текущий пользователь BAR_OWNER или BREW_OWNER.
     */
    public boolean isOwner() {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        return user != null && user.isOwner();
    }

    /**
     * Проверить, что текущий пользователь BAR_OWNER.
     */
    public boolean isBarOwner() {
        return securityContextHelper.isBarOwner();
    }

    /**
     * Проверить, что текущий пользователь BREW_OWNER.
     */
    public boolean isBrewOwner() {
        return securityContextHelper.isBrewOwner();
    }

    // ==================== LOCATION MEMBER CHECKS ====================

    /**
     * Проверить, что текущий пользователь является Manager указанного заведения.
     */
    public boolean isLocationManager(Long venueId) {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return false;
        }
        return locationMemberService.isLocationManager(venueId, userId);
    }

    /**
     * Проверить, что текущий пользователь является Employee указанного заведения.
     */
    public boolean isLocationEmployee(Long venueId) {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return false;
        }
        return locationMemberService.isLocationEmployee(venueId, userId);
    }

    /**
     * Проверить, что текущий пользователь является Manager или Employee указанного заведения.
     */
    public boolean isLocationMember(Long venueId) {
        return isLocationManager(venueId) || isLocationEmployee(venueId);
    }

    /**
     * Проверить, что текущий пользователь имеет указанную роль в заведении.
     */
    public boolean isLocationMember(Long venueId, RoleType roleType) {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return false;
        }
        return locationMemberService.isLocationMember(venueId, userId, roleType);
    }

    // ==================== VENUE ACCESS ====================

    /**
     * Проверить, что текущий пользователь имеет доступ к указанному заведению.
     * Доступ имеют: GLOBAL_ADMIN, BAR/BREW_OWNER (свой venueId), Manager/Employee (назначенный venueId).
     *
     * @return true если доступ есть
     */
    public boolean hasVenueAccess(Long venueId) {
        if (venueId == null) {
            return false;
        }

        // 1. GLOBAL_ADMIN — доступ ко всему
        if (isAdmin()) {
            return true;
        }

        // 2. BAR/BREW_OWNER — доступ к своему venueId
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user != null && user.isOwner() && venueId.equals(user.getVenueId())) {
            return true;
        }

        // 3. Manager/Employee — доступ к назначенному venueId
        return isLocationMember(venueId);
    }

    /**
     * Проверить, что текущий пользователь может управлять заведением.
     * Управление имеют: GLOBAL_ADMIN, BAR/BREW_OWNER (свой venueId), Manager (назначенный venueId).
     * Employee НЕ может управлять.
     */
    public boolean canManageVenue(Long venueId) {
        if (venueId == null) {
            return false;
        }

        // 1. GLOBAL_ADMIN — управляет всем
        if (isAdmin()) {
            return true;
        }

        // 2. BAR/BREW_OWNER — управляет своим venue
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user != null && user.isOwner() && venueId.equals(user.getVenueId())) {
            return true;
        }

        // 3. Manager — управляет своим venue
        return isLocationManager(venueId);
    }

    /**
     * Проверить, что текущий пользователь может назначать участников на заведение.
     * Назначать могут: GLOBAL_ADMIN, BAR/BREW_OWNER (свой venue), Manager (свой venue).
     */
    public boolean canAssignMembers(Long venueId) {
        if (venueId == null) {
            return false;
        }

        // GLOBAL_ADMIN — назначает везде
        if (isAdmin()) {
            return true;
        }

        // BAR/BREW_OWNER — назначает в своём venue
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user != null && user.isOwner() && venueId.equals(user.getVenueId())) {
            return true;
        }

        // Manager — назначает Employee (но не Manager) в своём venue
        return isLocationManager(venueId);
    }

    /**
     * Проверить, что текущий пользователь может назначать Employee.
     * Назначать Employee могут: GLOBAL_ADMIN, BAR/BREW_OWNER, LOCATION_MANAGER.
     */
    public boolean canAssignEmployee(Long venueId) {
        return canAssignMembers(venueId);
    }

    /**
     * Проверить, что текущий пользователь может назначать Manager.
     * Назначать Manager могут: GLOBAL_ADMIN, BAR/BREW_OWNER.
     */
    public boolean canAssignManager(Long venueId) {
        if (venueId == null) {
            return false;
        }

        if (isAdmin()) {
            return true;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        return user != null && user.isOwner() && venueId.equals(user.getVenueId());
    }

    // ==================== THROWING CHECKS ====================

    /**
     * Проверить, что текущий пользователь GLOBAL_ADMIN. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenAccessException("Доступен только для GLOBAL_ADMIN");
        }
    }

    /**
     * Проверить, что текущий пользователь BAR_OWNER или BREW_OWNER. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireOwner() {
        if (!isOwner()) {
            throw new ForbiddenAccessException("Доступен только для BAR_OWNER и BREW_OWNER");
        }
    }

    /**
     * Проверить, что текущий пользователь имеет доступ к заведению. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireVenueAccess(Long venueId) {
        if (!hasVenueAccess(venueId)) {
            throw new ForbiddenAccessException("У вас нет доступа к заведению ID=" + venueId);
        }
    }

    /**
     * Проверить, что текущий пользователь может управлять заведением. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireManageVenue(Long venueId) {
        if (!canManageVenue(venueId)) {
            throw new ForbiddenAccessException("У вас нет прав на управление заведением " + venueId);
        }
    }

    /**
     * Проверить, что текущий пользователь может назначать Manager. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireCanAssignManager(Long venueId) {
        if (!canAssignManager(venueId)) {
            throw new ForbiddenAccessException("Только GLOBAL_ADMIN или владелец заведения может назначать Manager");
        }
    }

    /**
     * Проверить, что текущий пользователь может назначать Employee. Выбрасывает ForbiddenAccessException если нет.
     */
    public void requireCanAssignEmployee(Long venueId) {
        if (!canAssignEmployee(venueId)) {
            throw new ForbiddenAccessException("Только GLOBAL_ADMIN, владелец заведения или Manager может назначать Employee");
        }
    }

    // ==================== HELPERS ====================

    /**
     * Получить venueId текущего пользователя.
     * Для BAR/BREW_OWNER — venueId из JWT.
     * Для LOCATION_MANAGER/EMPLOYEE — venueId из LocationMember.
     *
     * @return venueId или null если не найден
     */
    public Long getCurrentUserVenueId() {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            return null;
        }

        // 1. BAR/BREW_OWNER — venueId из JWT
        if (user.isOwner()) {
            return user.getVenueId();
        }

        // 2. LOCATION_MANAGER/EMPLOYEE — venueId из LocationMember
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }

        List<Long> venueIds = locationMemberService.findVenueIdsByUserId(userId);
        return venueIds.isEmpty() ? null : venueIds.get(0);
    }

    /**
     * Получить UUID текущего пользователя из SecurityContext.
     * externalId может быть UUID (из Auth Service) или числовым ID (из Bar Auth).
     * Для числовых ID возвращает null (они не поддерживают LocationMember).
     */
    private UUID getCurrentUserId() {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null || user.getExternalId() == null) {
            return null;
        }
        String externalId = user.getExternalId();
        try {
            return UUID.fromString(externalId);
        } catch (IllegalArgumentException e) {
            // Не UUID — числовой ID из Bar Auth, не поддерживает LocationMember
            return null;
        }
    }
}
