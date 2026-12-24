package dev.codelad.lunchservice.dto.response;

import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.security.Role;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Краткая информация о пользователе (для пагинированного списка).
 */
@Getter
@Builder
public class UserShortInfoResponse {

    private String id;
    private Role role;
    private String name;
    private Instant createdAt;

    public static UserShortInfoResponse from(User user) {
        return UserShortInfoResponse.builder()
                .id(user.getId().toString())
                .role(user.getRole())
                .name(user.getName())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
