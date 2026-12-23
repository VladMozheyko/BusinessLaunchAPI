package dev.codelad.lunchservice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Ответ при назначении Manager или Employee.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(
        description = "Результат успешного назначения на роль",
        example = "{\"userId\":\"550e8400-e29b-41d4-a716-446655440000\",\"roleType\":\"MANAGER\",\"assignedAt\":\"2026-12-24T01:00:00Z\",\"message\":\"Пользователь успешно назначен на роль Manager\"}"
)
public class AssignmentResponse {

    @Schema(description = "UUID назначенного пользователя", example = "550e8400-e29b-41d4-a716-446655440000")
    private UUID userId;

    @Schema(description = "Тип роли: MANAGER или EMPLOYEE", example = "MANAGER")
    private String roleType;

    @Schema(description = "Дата и время назначения", example = "2026-12-24T01:00:00Z")
    private Instant assignedAt;

    @Schema(description = "Сообщение об успешном назначении", example = "Пользователь успешно назначен на роль Manager")
    private String message;
}
