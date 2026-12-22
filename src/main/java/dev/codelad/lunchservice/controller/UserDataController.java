package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.config.swagger.ApiTags;
import dev.codelad.lunchservice.security.AuthenticatedUser;
import dev.codelad.lunchservice.security.PermissionService;
import dev.codelad.lunchservice.security.SecurityContextHelper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Контроллер для управления персональными данными пользователя.
 * Реализует требования 152-ФЗ о праве пользователя на удаление своих данных.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = ApiTags.USER_DATA, description = "Управление персональными данными пользователя")
public class UserDataController {

    private final dev.codelad.lunchservice.service.UserDataService userDataService;
    private final PermissionService permissionService;
    private final SecurityContextHelper securityContextHelper;

    /**
     * Удалить все персональные данные текущего пользователя.
     * <p>
     * Реализует требование 152-ФЗ ст. 14 ч. 5 — право субъекта на уничтожение ПД.
     * При удалении:
     * - Удаляется запись пользователя
     * - Анонимизируются бронирования (удаляются ПИ, но сохраняются для статистики)
     * <p>
     * Доступно только авторизованным пользователям для своих данных.
     */
    @DeleteMapping("/api/v1/user/data/my")
    @Operation(
            summary = "Удалить все персональные данные",
            description = "🛡️ **Требуется авторизация.** " +
                    "Удаляет все персональные данные текущего пользователя из микросервиса LunchService. " +
                    "При удалении: " +
                    "1. Запись пользователя удаляется " +
                    "2. Бронирования анонимизируются (удаляются телефон, email, имя) " +
                    "3. Статистические данные (количество броней, no-show) сохраняются для аналитики " +
                    "<br><br>" +
                    "<b>Важно:</b> Это действие необратимо. Все данные будут удалены навсегда."
    )
    @ApiResponse(responseCode = "200", description = "Персональные данные успешно удалены")
    @ApiResponse(responseCode = "404", description = "Пользователь не найден")
    public ResponseEntity<UserDataDeletionResponse> deleteMyData() {
        // Проверка авторизации
        permissionService.checkAuthenticated();

        // Получение текущего пользователя
        AuthenticatedUser currentUser = securityContextHelper.getCurrentUser();
        String externalId = currentUser.getExternalId();

        log.info("[USER_DATA_DELETION] Запрос на удаление ПД: externalId={}", externalId);

        // Удаление данных
        int bookingsAnonymized = userDataService.deleteUserData(externalId);

        log.info("[USER_DATA_DELETION] Данные успешно удалены: externalId={}, anonymizedBookings={}",
                externalId, bookingsAnonymized);

        return ResponseEntity.ok(new UserDataDeletionResponse(
                "Персональные данные успешно удалены",
                bookingsAnonymized
        ));
    }

    /**
     * Ответ об удалении персональных данных.
     */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class UserDataDeletionResponse {
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Сообщение о статусе удаления",
                example = "Персональные данные успешно удалены"
        )
        private String message;

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Количество анонимизированных бронирований",
                example = "5"
        )
        private int bookingsAnonymized;
    }
}
