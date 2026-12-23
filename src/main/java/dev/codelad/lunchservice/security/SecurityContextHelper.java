package dev.codelad.lunchservice.security;

import dev.codelad.lunchservice.exception.ForbiddenAccessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

/**
 * Утилита для получения информации о текущем пользователе из SecurityContext.
 * <p>
 * Это легковесный сервис, который НЕ должен зависеть от бизнес-логики.
 * Для проверок прав доступа используйте AuthorizationService.
 * <p>
 * Пример:
 * <pre>
 *   // Вместо: securityContextHelper.isLocationManager(venueId)
 *   // Используйте: authorizationService.isLocationManager(venueId)
 * </pre>
 */
@Slf4j
@Service
public class SecurityContextHelper {

    /**
     * Получить текущего пользователя (lenient — возвращает null если не аутентифицирован).
     */
    public AuthenticatedUser getAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user;
    }

    /**
     * Получить внутренний ID пользователя (null для Bar Auth).
     */
    public UUID getCurrentUserId() {
        AuthenticatedUser user = getAuthenticatedUser();
        return user != null ? user.getUserId() : null;
    }

    /**
     * Получить externalId пользователя (userUuid из Base Auth или user_id из Bar Auth).
     * Возвращается как String для поддержки UUID (550e8400-...) и числовых ID (1001, 2001).
     */
    public String getCurrentExternalId() {
        AuthenticatedUser user = getAuthenticatedUser();
        return user != null ? user.getExternalId() : null;
    }

    /**
     * Получить роль текущего пользователя.
     */
    public Role getCurrentUserRole() {
        AuthenticatedUser user = getAuthenticatedUser();
        return user != null ? user.getRole() : null;
    }

    /**
     * Проверить, есть ли у текущего пользователя указанная роль.
     */
    public boolean hasRole(Role role) {
        AuthenticatedUser user = getAuthenticatedUser();
        if (user == null) return false;
        return user.getAuthorities().stream()
                .anyMatch(a -> Objects.equals(a.getAuthority(), role.getAuthority()));
    }

    /**
     * Проверить, является ли пользователь глобальным администратором.
     */
    public boolean isAdmin() {
        return hasRole(Role.ROLE_GLOBAL_ADMIN);
    }

    /**
     * Проверить, является ли пользователь владельцем бара.
     */
    public boolean isBarOwner() {
        return hasRole(Role.ROLE_BAR_OWNER);
    }

    /**
     * Проверить, является ли пользователь владельцем пивоварни.
     */
    public boolean isBrewOwner() {
        return hasRole(Role.ROLE_BREW_OWNER);
    }

    /**
     * Проверить, является ли пользователь владельцем (бар или пивоварня).
     */
    public boolean isOwner() {
        return isBarOwner() || isBrewOwner();
    }

    // ==================== AUTHORIZATION CHECKS ====================

    /**
     * Проверить что пользователь является GLOBAL_ADMIN.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkGlobalAdminAccess() {
        if (!hasRole(Role.ROLE_GLOBAL_ADMIN)) {
            throw new ForbiddenAccessException("Доступен только для GLOBAL_ADMIN");
        }
    }

    /**
     * Проверить что пользователь является BAR_OWNER или BREW_OWNER.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkOwnerAccess() {
        AuthenticatedUser user = getCurrentUser();
        if (!user.isOwner()) {
            throw new ForbiddenAccessException("Доступлен только для BAR_OWNER и BREW_OWNER");
        }
    }

    /**
     * Проверить что пользователь является GLOBAL_ADMIN, BAR_OWNER или BREW_OWNER.
     * Выбрасывает ForbiddenAccessException если нет доступа.
     */
    public void checkGlobalAdminOrOwnerAccess() {
        AuthenticatedUser user = getCurrentUser();
        boolean hasAccess = hasRole(Role.ROLE_GLOBAL_ADMIN) || user.isOwner();
        if (!hasAccess) {
            throw new ForbiddenAccessException("Доступ запрещён");
        }
    }

    /**
     * Проверить что пользователь аутентифицирован.
     * Выбрасывает IllegalStateException если не аутентифицирован.
     */
    public void checkAuthenticated() {
        AuthenticatedUser user = getAuthenticatedUser();
        if (user == null) {
            throw new IllegalStateException("Пользователь не аутентифицирован");
        }
    }

    /**
     * Получить UUID назначателя (для LocationMember.assignedBy).
     * Для Bar Auth: конвертирует authUserId (Long) в UUID.
     * Для Auth Service: возвращает userId (UUID).
     */
    public UUID getCurrentUserAssignerId() {
        AuthenticatedUser user = getAuthenticatedUser();
        if (user == null) {
            return null;
        }
        // Для Bar Auth используем authUserId (Long) и конвертируем в UUID
        if (user.getAuthUserId() != null) {
            return UUID.nameUUIDFromBytes(user.getAuthUserId().toString().getBytes());
        }
        // Для Auth Service используем userId
        return user.getUserId();
    }

    /**
     * Получить текущего пользователя (strict — выбрасывает исключение если не аутентифицирован).
     */
    public AuthenticatedUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Пользователь не аутентифицирован");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user;
        }
        throw new IllegalStateException("Не удалось получить текущего пользователя");
    }
}
