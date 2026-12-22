package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.request.VenueProfileRequest;
import dev.codelad.lunchservice.dto.response.VenueProfileResponse;
import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.security.PermissionService;
import dev.codelad.lunchservice.security.Role;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.AuthorizationService;
import dev.codelad.lunchservice.service.LocationMemberService;
import dev.codelad.lunchservice.service.VenueProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Контроллер для управления карточками заведений.
 * BAR_OWNER/BREW_OWNER создают и редактируют карточки своих бизнес-ланчей.
 */
@Slf4j
@Tag(name = ApiTags.VENUE_PROFILES, description = ApiTags.VENUE_PROFILES_DESC)
@RestController
@RequestMapping("/api/v1/lunch/venue")
@RequiredArgsConstructor
public class VenueProfileController {

    private final VenueProfileService venueProfileService;
    private final SecurityContextHelper securityContextHelper;
    private final PermissionService permissionService;
    private final AuthorizationService authorizationService;
    private final LocationMemberService locationMemberService;

    @PostMapping
    @Operation(
            summary = "Создать или обновить карточку заведения",
            description = "Создаёт новую карточку бизнес-ланча или обновляет существующую. " +
                    "Включает название, описание, логотип и расписание работы по дням недели. " +
                    "<br><br>" +
                    "<b>Важно:</b> Карточка заведения уникальна по venueId — один venueId = одна карточка. " +
                    "Разные пользователи (Manager, Employee) могут работать с одной карточкой одного заведения. " +
                    "venueId берётся из JWT токена текущего пользователя.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "200", description = "Карточка создана или обновлена")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации данных")
    public ResponseEntity<VenueProfileResponse> createOrUpdate(
            @Parameter(description = "Данные карточки заведения", required = true)
            @Valid @RequestBody VenueProfileRequest request) {
        permissionService.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();

        log.info("[VENUE] Создание/обновление карточки: venueId={}", venueId);
        return ResponseEntity.ok(venueProfileService.createOrUpdate(venueId, request));
    }

    @GetMapping("/my")
    @Operation(
            summary = "Получить карточку моего заведения",
            description = "Возвращает активную карточку заведения текущего владельца. " +
                    "Не требует указания ID — возвращается карточка, привязанная к venueId текущего пользователя. " +
                    "При запросе автоматически подтягивает логотип из Food Service, если он доступен.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "200", description = "Карточка найдена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<VenueProfileResponse> getMyVenue() {
        permissionService.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();

        log.info("[VENUE] Просмотр карточки заведения пользователем: venueId={}", venueId);
        
        // Подтягиваем логотип из Food Service (если есть)
        venueProfileService.syncLogoFromFoodService(venueId);
        
        return ResponseEntity.ok(venueProfileService.getByVenueId(venueId));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Получить любую карточку заведения по ID",
            description = "Возвращает карточку заведения по уникальному ID. " +
                    "Доступно для Global Admin для просмотра любых карточек.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN}
    )
    @ApiResponse(responseCode = "200", description = "Карточка найдена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<VenueProfileResponse> getVenueById(@PathVariable Long id) {
        permissionService.checkGlobalAdminAccess();
        Role role = securityContextHelper.getCurrentUserRole();

        log.info("[VENUE] Просмотр карточки заведения {} глобальным админом: role={}",
                id, role);

        return ResponseEntity.ok(venueProfileService.getById(id));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Удалить карточку заведения",
            description = "Полное удаление карточки заведения. " +
                    "Доступно только владельцу карточки (BAR_OWNER / BREW_OWNER) и глобальному админу (GLOBAL_ADMIN).",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Карточка удалена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<Void> deleteVenueProfile(
            @Parameter(description = "ID карточки заведения", required = true)
            @PathVariable Long id) {
        permissionService.checkGlobalAdminOrOwnerAccess();
        venueProfileService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== MANAGER/EMPLOYEE MANAGEMENT ====================

    /**
     * Назначить Manager на заведение.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER.
     */
    @PostMapping("/{venueId}/manager")
    @Operation(
            summary = "Назначить Manager на заведение",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN** или **BAR_OWNER / BREW_OWNER** (с правом на это заведение). " +
                    "Назначает пользователя Manager указанного заведения. " +
                    "**На одно заведение может быть назначен только ОДИН Manager.** " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "200", description = "Manager успешно назначен")
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<Void> assignManager(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId,
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        authorizationService.requireCanAssignManager(venueId);
        
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID assignerId = parseExternalId(externalIdStr);

        locationMemberService.assignManager(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] Manager назначен: venueId={}, userId={}", venueId, userId);
        return ResponseEntity.ok().build();
    }

    /**
     * Назначить Employee на заведение.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER, LOCATION_MANAGER.
     */
    @PostMapping("/{venueId}/employee")
    @Operation(
            summary = "Назначить Employee на заведение",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**, **BAR_OWNER / BREW_OWNER**, **LOCATION_MANAGER** (с правом на это заведение). " +
                    "Назначает пользователя Employee указанного заведения. " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Employee успешно назначен")
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<Void> assignEmployee(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId,
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        authorizationService.requireCanAssignEmployee(venueId);
        
        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID assignerId = parseExternalId(externalIdStr);

        locationMemberService.assignEmployee(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] Employee назначен: venueId={}, userId={}", venueId, userId);
        return ResponseEntity.ok().build();
    }

    /**
     * Снять Manager с заведения.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER.
     */
    @DeleteMapping("/{venueId}/manager")
    @Operation(
            summary = "Снять Manager с заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN** или **BAR_OWNER / BREW_OWNER** (с правом на это заведение). " +
                    "Снимает текущего Manager с указанного заведения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Manager успешно снят")
    public ResponseEntity<Void> removeManager(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        authorizationService.requireCanAssignManager(venueId);
        
        locationMemberService.removeManager(venueId);
        log.info("[LOCATION_MEMBER] Manager снят: venueId={}", venueId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Снять Employee с заведения.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER.
     */
    @DeleteMapping("/{venueId}/employee")
    @Operation(
            summary = "Снять Employee с заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN** или **BAR_OWNER / BREW_OWNER** (с правом на это заведение). " +
                    "Снимает текущего Employee с указанного заведения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Employee успешно снят")
    public ResponseEntity<Void> removeEmployee(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        authorizationService.requireCanAssignManager(venueId);
        
        locationMemberService.removeEmployee(venueId);
        log.info("[LOCATION_MEMBER] Employee снят: venueId={}", venueId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Получить список участников заведения.
     * Доступ: GLOBAL_ADMIN, BAR/BREW_OWNER, LOCATION_MANAGER, EMPLOYEE.
     */
    @GetMapping("/{venueId}/members")
    @Operation(
            summary = "Получить список участников заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**, **BAR_OWNER / BREW_OWNER**, **LOCATION_MANAGER**, **EMPLOYEE** (с правом на это заведение). " +
                    "Возвращает список всех Manager и Employee указанного заведения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER, ApiTags.EMPLOYEE}
    )
    @ApiResponse(responseCode = "200", description = "Список участников получен")
    public ResponseEntity<List<LocationMember>> getMembers(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        authorizationService.requireVenueAccess(venueId);
        
        List<LocationMember> members = locationMemberService.findByVenueId(venueId);
        return ResponseEntity.ok(members);
    }

    /**
     * Преобразовать externalId в UUID.
     */
    private UUID parseExternalId(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(externalId);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
