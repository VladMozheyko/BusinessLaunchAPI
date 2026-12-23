package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.request.VenueProfileRequest;
import dev.codelad.lunchservice.dto.response.AssignmentResponse;
import dev.codelad.lunchservice.dto.response.VenueProfileResponse;
import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.exception.ForbiddenAccessException;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.AuthorizationService;
import dev.codelad.lunchservice.service.LocationMemberService;
import dev.codelad.lunchservice.service.VenueProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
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
        securityContextHelper.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();

        log.info("[VENUE] Создание/обновление карточки: venueId={}", venueId);
        return ResponseEntity.ok(venueProfileService.createOrUpdate(venueId, request));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Получить карточку заведения",
            description = "Возвращает активную карточку заведения по ID. " +
                    "Этот endpoint ПУБЛИЧНЫЙ — не требует авторизации.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.USER}
    )
    @ApiResponse(responseCode = "200", description = "Карточка найдена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<VenueProfileResponse> getVenueById(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long id) {
        log.info("[VENUE] Просмотр карточки заведения: venueId={}", id);
        return ResponseEntity.ok(venueProfileService.getByVenueId(id));
    }

    @GetMapping("/my")
    @Operation(
            summary = "Получить карточку моего заведения",
            description = "Возвращает активную карточку заведения текущего владельца. " +
                    "Не требует указания ID — возвращается карточка, привязанная к venueId текущего пользователя. " +
                    "Логотип берётся из базы данных (обновляется фоновой синхронизацией).",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "200", description = "Карточка найдена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<VenueProfileResponse> getMyVenue() {
        securityContextHelper.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();

        log.info("[VENUE] Просмотр карточки заведения пользователем: venueId={}", venueId);
        return ResponseEntity.ok(venueProfileService.getByVenueId(venueId));
    }

    @DeleteMapping("/my")
    @Operation(
            summary = "Удалить карточку своего заведения",
            description = "Полное удаление карточки заведения. " +
                    "Доступно только владельцу карточки (BAR_OWNER / BREW_OWNER) для своего заведения. " +
                    "venueId берётся из JWT токена текущего пользователя.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Карточка удалена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<Void> deleteVenueProfile() {
        securityContextHelper.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        venueProfileService.deleteByVenueId(venueId);
        return ResponseEntity.noContent().build();
    }

    // ==================== MANAGER/EMPLOYEE MANAGEMENT ====================

    /**
     * Назначить Manager на заведение.
     * Доступ: BAR/BREW_OWNER (свой venueId из JWT).
     */
    @PostMapping("/manager")
    @Operation(
            summary = "Назначить Manager на заведение",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **BAR_OWNER / BREW_OWNER** (свой venueId из JWT). " +
                    "Назначает пользователя Manager указанного заведения. " +
                    "**На одно заведение может быть назначен только ОДИН Manager.** " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(
            responseCode = "200",
            description = "Manager успешно назначен",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = AssignmentResponse.class)
            )
    )
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<AssignmentResponse> assignManager(
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        securityContextHelper.checkOwnerAccess();
        Long venueId = authorizationService.getCurrentUserVenueId();
        if (venueId == null) {
            throw new IllegalStateException("Не удалось определить venueId для текущего пользователя");
        }
        authorizationService.requireCanAssignManager(venueId);
        
        UUID assignerId = securityContextHelper.getCurrentUserAssignerId();
        
        LocationMember member = locationMemberService.assignManager(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] Manager назначен: venueId={}, userId={}", venueId, userId);
        
        AssignmentResponse response = AssignmentResponse.builder()
                .userId(userId)
                .roleType(member.getRoleType().name())
                .assignedAt(member.getAssignedAt())
                .message("Пользователь успешно назначен на роль Manager")
                .build();
        
        return ResponseEntity.ok(response);
    }

    /**
     * Назначить Employee на заведение.
     * Доступ: BAR/BREW_OWNER (свой venueId из JWT), LOCATION_MANAGER (назначенный venueId).
     */
    @PostMapping("/employee")
    @Operation(
            summary = "Назначить Employee на заведение",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **BAR_OWNER / BREW_OWNER** (свой venueId из JWT), " +
                    "**LOCATION_MANAGER** (назначенный venueId). " +
                    "Назначает пользователя Employee указанного заведения. " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(
            responseCode = "200",
            description = "Employee успешно назначен",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = AssignmentResponse.class)
            )
    )
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<AssignmentResponse> assignEmployee(
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        Long venueId = authorizationService.getCurrentUserVenueId();
        if (venueId == null) {
            throw new ForbiddenAccessException("Не удалось определить venueId для текущего пользователя");
        }
        authorizationService.requireCanAssignEmployee(venueId);
        
        UUID assignerId = securityContextHelper.getCurrentUserAssignerId();
        
        LocationMember member = locationMemberService.assignEmployee(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] Employee назначен: venueId={}, userId={}", venueId, userId);
        
        AssignmentResponse response = AssignmentResponse.builder()
                .userId(userId)
                .roleType(member.getRoleType().name())
                .assignedAt(member.getAssignedAt())
                .message("Пользователь успешно назначен на роль Employee")
                .build();
        
        return ResponseEntity.ok(response);
    }

    /**
     * Снять Manager с заведения.
     * Доступ: BAR/BREW_OWNER (свой venueId из JWT).
     */
    @DeleteMapping("/manager")
    @Operation(
            summary = "Снять Manager с заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **BAR_OWNER / BREW_OWNER** (свой venueId из JWT). " +
                    "Снимает текущего Manager с указанного заведения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Manager успешно снят")
    public ResponseEntity<Void> removeManager() {
        securityContextHelper.checkOwnerAccess();
        Long venueId = authorizationService.getCurrentUserVenueId();
        if (venueId == null) {
            throw new IllegalStateException("Не удалось определить venueId для текущего пользователя");
        }
        authorizationService.requireCanAssignManager(venueId);
        
        locationMemberService.removeManager(venueId);
        log.info("[LOCATION_MEMBER] Manager снят: venueId={}", venueId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Снять Employee с заведения.
     * Доступ: BAR/BREW_OWNER (свой venueId из JWT), LOCATION_MANAGER (назначенный venueId).
     */
    @DeleteMapping("/employee")
    @Operation(
            summary = "Снять Employee с заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **BAR_OWNER / BREW_OWNER** (свой venueId из JWT), " +
                    "**LOCATION_MANAGER** (назначенный venueId). " +
                    "Снимает текущего Employee с указанного заведения.",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "204", description = "Employee успешно снят")
    public ResponseEntity<Void> removeEmployee() {
        Long venueId = authorizationService.getCurrentUserVenueId();
        if (venueId == null) {
            throw new ForbiddenAccessException("Не удалось определить venueId для текущего пользователя");
        }
        authorizationService.requireCanAssignEmployee(venueId);
        
        locationMemberService.removeEmployee(venueId);
        log.info("[LOCATION_MEMBER] Employee снят: venueId={}", venueId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Получить список участников своего заведения.
     * Доступ: BAR/BREW_OWNER (свой venueId из JWT), LOCATION_MANAGER (назначенный venueId), EMPLOYEE (назначенный venueId).
     */
    @GetMapping("/my/members")
    @Operation(
            summary = "Получить список участников своего заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **BAR_OWNER / BREW_OWNER** (свой venueId из JWT), " +
                    "**LOCATION_MANAGER** (назначенный venueId), **EMPLOYEE** (назначенный venueId). " +
                    "Возвращает список всех Manager и Employee заведения, к которому привязан пользователь. " +
                    "venueId берётся из JWT токена текущего пользователя (для OWNER) " +
                    "или проверяется привязка через LocationMember (для MANAGER/EMPLOYEE).",
            tags = {ApiTags.VENUE_PROFILES, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER, ApiTags.EMPLOYEE}
    )
    @ApiResponse(responseCode = "200", description = "Список участников получен")
    public ResponseEntity<List<LocationMember>> getMyVenueMembers() {
        securityContextHelper.checkAuthenticated();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        
        // Проверяем что пользователь имеет доступ к этому заведению
        authorizationService.requireVenueAccess(venueId);
        
        log.info("[LOCATION_MEMBER] Пользователь получает список участников своего заведения: venueId={}", venueId);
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
