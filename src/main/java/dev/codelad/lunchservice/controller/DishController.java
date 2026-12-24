package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.request.CreateDishRequest;
import dev.codelad.lunchservice.dto.request.UpdateDishRequest;
import dev.codelad.lunchservice.dto.response.DishResponse;
import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.AuthorizationService;
import dev.codelad.lunchservice.service.DishService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Контроллер для управления блюдами.
 */
@Tag(name = ApiTags.DISHES, description = ApiTags.DISHES_DESC)
@RestController
@RequestMapping("/api/v1/lunch")
@RequiredArgsConstructor
public class DishController {

    private final DishService dishService;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;

    @PostMapping("/dish")
    @Operation(
            summary = "Создание блюда",
            description = "Создаёт новое блюдо в указанной категории. " +
                    "Категория должна принадлежать заведению текущего пользователя. " +
                    "Название блюда должно быть уникальным для категории.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "201", description = "Блюдо успешно создано")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации данных")
    @ApiResponse(responseCode = "404", description = "Категория не найдена")
    public ResponseEntity<DishResponse> createDish(
            @Parameter(description = "Данные для создания блюда", required = true)
            @Valid @RequestBody CreateDishRequest request) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        Dish dish = dishService.createDish(request, venueId);
        return ResponseEntity.status(HttpStatus.CREATED).body(DishResponse.from(dish));
    }

    @GetMapping("/dish")
    @Operation(
            summary = "Получить все блюда категории",
            description = "Возвращает все активные блюда для указанной категории. " +
                    "Доступно без авторизации (публичный endpoint).",
            tags = {ApiTags.DISHES}
    )
    @ApiResponse(responseCode = "200", description = "Список блюд")
    public List<DishResponse> findByCategoryId(
            @Parameter(description = "ID категории", required = true)
            @RequestParam Long categoryId) {
        return dishService.findByCategoryId(categoryId);
    }

    @GetMapping("/dish/my")
    @Operation(
            summary = "Получить все мои блюда для заведения",
            description = "Возвращает все блюда для заведения текущего пользователя. " +
                    "Доступно для BAR/BREW OWNER, LOCATION_MANAGER и LOCATION_EMPLOYEE. " +
                    "GLOBAL_ADMIN не имеет доступа к этому endpoint.",
            tags = {ApiTags.DISHES, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER, ApiTags.EMPLOYEE}
    )
    @ApiResponse(responseCode = "200", description = "Список блюд")
    public List<DishResponse> findMyDishesByVenueId() {
        // GLOBAL_ADMIN не имеет доступа
        securityContextHelper.checkAuthenticated();
        if (securityContextHelper.isAdmin()) {
            throw new dev.codelad.lunchservice.exception.ForbiddenAccessException(
                    "Доступ запрещён для GLOBAL_ADMIN");
        }

        Long venueId = authorizationService.getCurrentUserVenueId();
        if (venueId == null) {
            throw new dev.codelad.lunchservice.exception.ForbiddenAccessException(
                    "Не удалось определить заведение для текущего пользователя");
        }

        // Проверяем, что пользователь имеет доступ к заведению (owner/manager/employee)
        if (!authorizationService.hasVenueAccess(venueId)) {
            throw new dev.codelad.lunchservice.exception.ForbiddenAccessException(
                    "У вас нет доступа к заведению ID=" + venueId);
        }

        return dishService.findByVenueId(venueId);
    }

    @PutMapping("/dish/{id}")
    @Operation(
            summary = "Обновление блюда",
            description = "Обновляет price, weight или weightUnit блюда. Можно обновлять только указанные поля.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Блюдо обновлено")
    @ApiResponse(responseCode = "404", description = "Блюдо не найдено")
    public ResponseEntity<DishResponse> updateDish(
            @Parameter(description = "UUID блюда", required = true)
            @PathVariable UUID id,
            @Parameter(description = "Новые значения price/weight/weightUnit", required = true)
            @Valid @RequestBody UpdateDishRequest request) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        Dish dish = dishService.updateDish(id, request, venueId);
        return ResponseEntity.ok(DishResponse.from(dish));
    }

    @PatchMapping("/dish/{id}/availability")
    @Operation(
            summary = "Переключить доступность",
            description = "Переключает блюдо между доступным и недоступным состояниями. " +
                    "Доступно для GL, BAR/BREW OWNER и LM.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Доступность обновлена")
    @ApiResponse(responseCode = "404", description = "Блюдо не найдено")
    public ResponseEntity<DishResponse> toggleAvailability(
            @Parameter(description = "UUID блюда", required = true)
            @PathVariable UUID id) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        Dish dish = dishService.toggleAvailability(id, venueId);
        return ResponseEntity.ok(DishResponse.from(dish));
    }

    @PatchMapping("/dish/{id}/free-addon")
    @Operation(
            summary = "Переключить isFreeAddon",
            description = "Переключает флаг «бесплатное дополнение» (хлеб, компот и т.д.). " +
                    "Доступно для GL, BAR/BREW OWNER и LM.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Флаг обновлён")
    @ApiResponse(responseCode = "404", description = "Блюдо не найдено")
    public ResponseEntity<DishResponse> toggleFreeAddon(
            @Parameter(description = "UUID блюда", required = true)
            @PathVariable UUID id) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        Dish dish = dishService.toggleFreeAddon(id, venueId);
        return ResponseEntity.ok(DishResponse.from(dish));
    }

    @DeleteMapping("/dish/{id}")
    @Operation(
            summary = "Скрыть блюдо (мягкое удаление)",
            description = "Скрывает блюдо (устанавливает isActive=false). Блюдо больше не отображается в списке.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "204", description = "Блюдо скрыто")
    @ApiResponse(responseCode = "404", description = "Блюдо не найдено")
    public ResponseEntity<Void> hideDish(
            @Parameter(description = "UUID блюда", required = true)
            @PathVariable UUID id) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        dishService.hideDish(id, venueId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/dish/{id}/hard")
    @Operation(
            summary = "Физическое удаление блюда",
            description = "Полное физическое удаление блюда. Только для GLOBAL_ADMIN. " +
                    "Нельзя удалить блюдо с активными заказами или скрытое блюдо.",
            tags = {ApiTags.DISHES, ApiTags.GLOBAL_ADMIN}
    )
    @ApiResponse(responseCode = "204", description = "Блюдо физически удалено")
    @ApiResponse(responseCode = "404", description = "Блюдо не найдено")
    @ApiResponse(responseCode = "409", description = "Нельзя удалить: есть активные заказы или блюдо скрыто")
    public ResponseEntity<Void> hardDeleteDish(
            @Parameter(description = "UUID блюда", required = true)
            @PathVariable UUID id) {
        securityContextHelper.checkGlobalAdminAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        dishService.hardDeleteDish(id, venueId);
        return ResponseEntity.noContent().build();
    }
}
