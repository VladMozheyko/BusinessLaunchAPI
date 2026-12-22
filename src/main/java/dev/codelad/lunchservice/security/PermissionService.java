package dev.codelad.lunchservice.security;

import dev.codelad.lunchservice.exception.ForbiddenAccessException;
import dev.codelad.lunchservice.service.AuthorizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Сервис для проверки прав доступа.
 * Заменяет @PreAuthorize — вся логика авторизации здесь.
 * <p>
 * Примеры использования:
 * - checkOwnerAccess(authenticatedUser) — проверка BAR_OWNER/BREW_OWNER
 * - checkGlobalAdminAccess(authenticatedUser) — проверка GLOBAL_ADMIN
 * - checkVenueAccess(authenticatedUser, venueId) — проверка доступа к заведению
 * - checkManagerAccess(authenticatedUser, venueId) — проверка что пользователь менеджер заведения
 */
@Service
@RequiredArgsConstructor
public class PermissionService {

    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;

    /**
     * Проверить что пользователь является GLOBAL_ADMIN.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkGlobalAdminAccess() {
        if (!securityContextHelper.hasRole(Role.ROLE_GLOBAL_ADMIN)) {
            throw new ForbiddenAccessException("Доступен только для GLOBAL_ADMIN");
        }
    }

    /**
     * Проверить что пользователь является BAR_OWNER или BREW_OWNER.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkOwnerAccess() {
        AuthenticatedUser user = securityContextHelper.getCurrentUser();
        if (!user.isOwner()) {
            throw new ForbiddenAccessException("Доступен только для BAR_OWNER и BREW_OWNER");
        }
    }

    /**
     * Проверить что пользователь является GLOBAL_ADMIN, BAR_OWNER или BREW_OWNER.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkGlobalAdminOrOwnerAccess() {
        AuthenticatedUser user = securityContextHelper.getCurrentUser();
        boolean hasAccess = securityContextHelper.hasRole(Role.ROLE_GLOBAL_ADMIN) || user.isOwner();
        if (!hasAccess) {
            throw new ForbiddenAccessException("Доступ запрещён");
        }
    }

    /**
     * Проверить что пользователь является GLOBAL_ADMIN или BAR_OWNER.
     */
    public void checkGlobalAdminOrBarOwnerAccess() {
        AuthenticatedUser user = securityContextHelper.getCurrentUser();
        boolean hasAccess = securityContextHelper.hasRole(Role.ROLE_GLOBAL_ADMIN) || user.isBarOwner();
        if (!hasAccess) {
            throw new ForbiddenAccessException("Доступ запрещён");
        }
    }

    /**
     * Проверить что пользователь является GLOBAL_ADMIN или BREW_OWNER.
     */
    public void checkGlobalAdminOrBrewOwnerAccess() {
        AuthenticatedUser user = securityContextHelper.getCurrentUser();
        boolean hasAccess = securityContextHelper.hasRole(Role.ROLE_GLOBAL_ADMIN) || user.isBrewOwner();
        if (!hasAccess) {
            throw new ForbiddenAccessException("Доступ запрещён");
        }
    }

    /**
     * Проверить что пользователь является менеджером указанного заведения.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER (свой venueId), LOCATION_MANAGER (назначенный venueId).
     */
    public void checkManagerAccess(Long venueId) {
        if (!authorizationService.hasVenueAccess(venueId)) {
            throw new ForbiddenAccessException("Доступен только для GLOBAL_ADMIN, BAR/BREW_OWNER или LOCATION_MANAGER");
        }
    }

    /**
     * Проверить что пользователь является владельцем или менеджером заведения.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER (свой venueId), LOCATION_MANAGER/EMPLOYEE (назначенный venueId).
     */
    public void checkVenueAccess(Long venueId) {
        if (!authorizationService.hasVenueAccess(venueId)) {
            throw new ForbiddenAccessException("У вас нет доступа к заведению " + venueId);
        }
    }

    /**
     * Проверить что пользователь имеет указанную роль.
     */
    public void checkRole(Role requiredRole) {
        if (!securityContextHelper.hasRole(requiredRole)) {
            throw new ForbiddenAccessException("Требуемая роль: " + requiredRole);
        }
    }

    /**
     * Проверить что пользователь аутентифицирован.
     */
    public void checkAuthenticated() {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            throw new IllegalStateException("Пользователь не аутентифицирован");
        }
    }
}
