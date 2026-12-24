package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.dto.response.PageResponse;
import dev.codelad.lunchservice.dto.response.UserInfoResponse;
import dev.codelad.lunchservice.dto.response.UserShortInfoResponse;
import dev.codelad.lunchservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Контроллер для работы с пользователями.
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Tag(name = ApiTags.USERS, description = "Контроллер для работы с пользователями")
public class UserController {

    private final UserService userService;

    /**
     * Получить список пользователей с пагинацией.
     * <p>
     * Поддерживаемые параметры запроса:
     * <ul>
     *   <li><b>page</b> — номер страницы (по умолчанию 0)</li>
     *   <li><b>size</b> — размер страницы (по умолчанию 20, макс. 100)</li>
     *   <li><b>sortBy</b> — поле сортировки: id, name, createdAt (по умолчанию id)</li>
     *   <li><b>direction</b> — направление: asc, desc (по умолчанию asc)</li>
     * </ul>
     * Пример: GET /api/admin/users?page=0&size=20&sortBy=id&direction=asc
     */
    @GetMapping
    @Operation(
            summary = "Получить список пользователей",
            description = "Возвращает пагинированный список пользователей с краткой информацией. "
                    + "Поддерживает сортировку по полям: id, name, createdAt. "
                    + "Доступно только для авторизованных пользователей с правами глобального администратора."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Список пользователей успешно получен",
                    content = @Content(schema = @Schema(implementation = PageResponse.class))
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Пользователь не аутентифицирован",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "Недостаточно прав для выполнения операции",
                    content = @Content
            )
    })
    public ResponseEntity<PageResponse<UserShortInfoResponse>> listAll(
            @Parameter(description = "Номер страницы (начинается с 0)", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,

            @Parameter(description = "Размер страницы (макс. 100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,

            @Parameter(description = "Поле сортировки: id, name, createdAt", example = "id")
            @RequestParam(defaultValue = "id") @Pattern(regexp = "id|name|createdAt") String sortBy,

            @Parameter(description = "Направление сортировки: asc или desc", example = "asc")
            @RequestParam(defaultValue = "asc") @Pattern(regexp = "asc|desc") String direction) {

        Sort sort = "asc".equalsIgnoreCase(direction)
                ? Sort.by(Sort.Order.asc(sortBy))
                : Sort.by(Sort.Order.desc(sortBy));

        Page<UserShortInfoResponse> result = userService.getShortListInfo(
                PageRequest.of(page, size, sort));

        var response = PageResponse.<UserShortInfoResponse>builder()
                .content(result.getContent())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .number(result.getNumber())
                .size(result.getSize())
                .build();
        return ResponseEntity.ok().body(response);
    }

    /**
     * Получить полную информацию о пользователе по ID.
     * Возвращает расширенные данные: externalId, имя, роли, дата создания аккаунта, дата последнего обновления.
     */
    @GetMapping("/{id}")
    @Operation(
            summary = "Получить информацию о пользователе",
            description = "Возвращает полную информацию о пользователе по его уникальному идентификатору. "
                    + "Включает: externalId, ФИО, список ролей, дату регистрации и дату последнего обновления. "
                    + "Доступно только для авторизованных пользователей с правами глобального администратора."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Информация о пользователе успешно получена",
                    content = @Content(schema = @Schema(implementation = UserInfoResponse.class))
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Пользователь не аутентифицирован",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "Недостаточно прав для выполнения операции",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Пользователь с указанным ID не найден",
                    content = @Content
            )
    })
    public ResponseEntity<UserInfoResponse> getById(
            @Parameter(
                    description = "Уникальный идентификатор пользователя в системе",
                    example = "550e8400-e29b-41d4-a716-446655440000",
                    required = true
            )
            @PathVariable String id) {

        UserInfoResponse response = userService.getFullInfo(java.util.UUID.fromString(id));
        return ResponseEntity.ok().body(response);
    }
}
