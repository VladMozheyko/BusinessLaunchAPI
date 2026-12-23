package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.request.CreateCategoryRequest;
import dev.codelad.lunchservice.dto.response.CategoryFullResponse;
import dev.codelad.lunchservice.dto.response.CategoryResponse;
import dev.codelad.lunchservice.entity.Category;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import dev.codelad.lunchservice.service.CategoryService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Контроллер для управления категориями блюд.
 */
@Tag(name = ApiTags.CATEGORIES, description = ApiTags.CATEGORIES_DESC)
@RestController
@RequestMapping("/api/v1/lunch")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;
    private final SecurityContextHelper securityContextHelper;

    @PostMapping("/category")
    @Operation(
            summary = "Создание категории",
            description = "Создаёт новую категорию блюд. venueId берётся из JWT токена текущего пользователя.",
            tags = {ApiTags.CATEGORIES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "201", description = "Категория успешно создана")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации данных")
    public ResponseEntity<CategoryResponse> createCategory(
            @Parameter(description = "Данные для создания категории", required = true)
            @Valid @RequestBody CreateCategoryRequest request) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        Category category = categoryService.createCategory(request, venueId);
        return ResponseEntity.status(HttpStatus.CREATED).body(CategoryResponse.from(category));
    }

    @GetMapping("/categories")
    @Operation(
            summary = "Получить все категории с блюдами",
            description = "Возвращает все категории для заведения вместе со всеми блюдами. " +
                    "Параметры: includeHiddenCategories - включать скрытые категории, " +
                    "includeHiddenDishes - включать скрытые блюда. " +
                    "Этот endpoint ПУБЛИЧНЫЙ — не требует авторизации.",
            tags = {ApiTags.CATEGORIES, ApiTags.USER}
    )
    @ApiResponse(responseCode = "200", description = "Список категорий с блюдами")
    public ResponseEntity<List<CategoryFullResponse>> getAllCategoriesWithDishes(
            @Parameter(description = "ID заведения", required = true)
            @RequestParam("venueId") Long venueId,
            @Parameter(description = "Включать скрытые категории (по умолчанию false)")
            @RequestParam(defaultValue = "false") boolean includeHiddenCategories,
            @Parameter(description = "Включать скрытые блюда (по умолчанию false)")
            @RequestParam(defaultValue = "false") boolean includeHiddenDishes) {
        
        List<CategoryFullResponse.CategoryWithDishes> categoriesWithDishes = 
                categoryService.findAllWithDishes(venueId, includeHiddenCategories, includeHiddenDishes);
        
        List<CategoryFullResponse> responses = categoriesWithDishes.stream()
                .map(CategoryFullResponse::from)
                .toList();
        
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/category/my")
    @Operation(
            summary = "Получить все мои категории для заведения",
            description = "Возвращает все категории для заведения текущего пользователя. " +
                    "venueId берётся из JWT токена. " +
                    "includeHidden - включать скрытые категории (по умолчанию false).",
            tags = {ApiTags.CATEGORIES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Список категорий")
    public List<CategoryResponse> findMyCategoriesByVenueId(
            @Parameter(description = "Включать скрытые категории (по умолчанию false)")
            @RequestParam(defaultValue = "false") boolean includeHidden) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        return categoryService.findByVenueId(venueId, includeHidden);
    }

    @PatchMapping("/category/{id}/toggle")
    @Operation(
            summary = "Переключить видимость категории",
            description = "Если категория скрыта — покажет, если показана — скроет. " +
                    "Это позволяет создавать категории с тем же названием повторно.",
            tags = {ApiTags.CATEGORIES, ApiTags.GLOBAL_ADMIN, ApiTags.BAR_BREW_OWNER, ApiTags.LOCATION_MANAGER}
    )
    @ApiResponse(responseCode = "200", description = "Категория обновлена")
    @ApiResponse(responseCode = "404", description = "Категория не найдена")
    public ResponseEntity<CategoryResponse> toggleCategory(
            @Parameter(description = "ID категории", required = true)
            @PathVariable Long id) {
        securityContextHelper.checkGlobalAdminOrOwnerAccess();
        Category category = categoryService.toggleCategory(id);
        return ResponseEntity.ok(CategoryResponse.from(category));
    }

    @DeleteMapping("/category/{id}/hard")
    @Operation(
            summary = "Физическое удаление категории",
            description = "Полное физическое удаление категории вместе со всеми связанными блюдами. " +
                    "Только для BAR/BREW OWNER. " +
                    "Только владелец категории может её удалить.",
            tags = {ApiTags.CATEGORIES, ApiTags.BAR_BREW_OWNER}
    )
    @ApiResponse(responseCode = "204", description = "Категория физически удалена")
    @ApiResponse(responseCode = "404", description = "Категория не найдена")
    public ResponseEntity<Void> hardDeleteCategory(
            @Parameter(description = "ID категории", required = true)
            @PathVariable Long id) {
        securityContextHelper.checkOwnerAccess();
        Long venueId = securityContextHelper.getAuthenticatedUser().getVenueId();
        categoryService.hardDeleteCategory(id, venueId);
        return ResponseEntity.noContent().build();
    }
}
