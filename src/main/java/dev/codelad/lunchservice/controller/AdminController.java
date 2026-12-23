package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.response.VenueProfileResponse;
import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.security.Role;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.LocationMemberService;
import dev.codelad.lunchservice.service.VenueProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;


@Slf4j
@Tag(name = ApiTags.ADMIN, description = ApiTags.ADMIN_DESC)
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {

    private final SecurityContextHelper securityContextHelper;
    private final VenueProfileService venueProfileService;
    private final LocationMemberService locationMemberService;


    @GetMapping("/venue/{id}/profile")
    @Operation(
            summary = "Получить любую карточку заведения по ID",
            description = "Возвращает карточку заведения по уникальному ID. " +
                    "Доступно для Global Admin для просмотра любых карточек."
    )
    @ApiResponse(responseCode = "200", description = "Карточка найдена")
    @ApiResponse(responseCode = "404", description = "Карточка не найдена")
    public ResponseEntity<VenueProfileResponse> getVenueById(@PathVariable Long id) {
        securityContextHelper.checkGlobalAdminAccess();
        Role role = securityContextHelper.getCurrentUserRole();

        log.info("[VENUE] Просмотр карточки заведения {} глобальным админом: role={}",
                id, role);

        return ResponseEntity.ok(venueProfileService.getById(id));
    }

    /**
     * Получить список участников заведения (только GLOBAL_ADMIN).
     */
    @GetMapping("/venue/{venueId}/members")
    @Operation(
            summary = "Получить список участников заведения",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**. " +
                    "Возвращает список всех Manager и Employee указанного заведения по venueId."
    )
    @ApiResponse(responseCode = "200", description = "Список участников получен")
    public ResponseEntity<List<LocationMember>> getVenueMembers(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        securityContextHelper.checkGlobalAdminAccess();
        
        log.info("[LOCATION_MEMBER] GLOBAL_ADMIN получает список участников: venueId={}", venueId);
        List<LocationMember> members = locationMemberService.findByVenueId(venueId);
        return ResponseEntity.ok(members);
    }

    /**
     * Назначить Manager на заведение (только GLOBAL_ADMIN).
     */
    @PostMapping("/venue/{venueId}/manager")
    @Operation(
            summary = "Назначить Manager на заведение (GLOBAL_ADMIN)",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**. " +
                    "Назначает пользователя Manager указанного заведения. " +
                    "**На одно заведение может быть назначен только ОДИН Manager.** " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения."
    )
    @ApiResponse(responseCode = "200", description = "Manager успешно назначен")
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<Void> assignManager(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId,
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        securityContextHelper.checkGlobalAdminAccess();

        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID assignerId = parseExternalId(externalIdStr);

        locationMemberService.assignManager(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] GLOBAL_ADMIN назначает Manager: venueId={}, userId={}", venueId, userId);
        return ResponseEntity.ok().build();
    }

    /**
     * Назначить Employee на заведение (только GLOBAL_ADMIN).
     */
    @PostMapping("/venue/{venueId}/employee")
    @Operation(
            summary = "Назначить Employee на заведение (GLOBAL_ADMIN)",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**. " +
                    "Назначает пользователя Employee указанного заведения. " +
                    "Query параметр: `userId` (UUID) — ID пользователя для назначения."
    )
    @ApiResponse(responseCode = "200", description = "Employee успешно назначен")
    @ApiResponse(responseCode = "409", description = "Пользователь уже назначен на это заведение")
    public ResponseEntity<Void> assignEmployee(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId,
            @Parameter(description = "UUID пользователя для назначения", required = true)
            @RequestParam UUID userId) {
        securityContextHelper.checkGlobalAdminAccess();

        String externalIdStr = securityContextHelper.getCurrentExternalId();
        UUID assignerId = parseExternalId(externalIdStr);

        locationMemberService.assignEmployee(venueId, userId, assignerId);
        log.info("[LOCATION_MEMBER] GLOBAL_ADMIN назначает Employee: venueId={}, userId={}", venueId, userId);
        return ResponseEntity.ok().build();
    }

    /**
     * Снять Manager с заведения (только GLOBAL_ADMIN).
     */
    @DeleteMapping("/venue/{venueId}/manager")
    @Operation(
            summary = "Снять Manager с заведения (GLOBAL_ADMIN)",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**. " +
                    "Снимает текущего Manager с указанного заведения."
    )
    @ApiResponse(responseCode = "204", description = "Manager успешно снят")
    public ResponseEntity<Void> removeManager(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        securityContextHelper.checkGlobalAdminAccess();

        locationMemberService.removeManager(venueId);
        log.info("[LOCATION_MEMBER] GLOBAL_ADMIN снимает Manager: venueId={}", venueId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Снять Employee с заведения (только GLOBAL_ADMIN).
     */
    @DeleteMapping("/venue/{venueId}/employee")
    @Operation(
            summary = "Снять Employee с заведения (GLOBAL_ADMIN)",
            description = "🛡️ **Требуется авторизация.** " +
                    "Доступ: **GLOBAL_ADMIN**. " +
                    "Снимает текущего Employee с указанного заведения."
    )
    @ApiResponse(responseCode = "204", description = "Employee успешно снят")
    public ResponseEntity<Void> removeEmployee(
            @Parameter(description = "ID заведения", required = true)
            @PathVariable Long venueId) {
        securityContextHelper.checkGlobalAdminAccess();

        locationMemberService.removeEmployee(venueId);
        log.info("[LOCATION_MEMBER] GLOBAL_ADMIN снимает Employee: venueId={}", venueId);
        return ResponseEntity.noContent().build();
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
