package dev.codelad.lunchservice.dto.response;

import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.security.Role;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

/**
 * Полная информация о пользователе.
 */
@Getter
@Builder
public class UserInfoResponse {

    private String id;
    private String externalId;
    private List<String> roles;
    private String name;
    private Instant createdAt;
    private Instant updatedAt;

    public static UserInfoResponse from(User user) {
        return UserInfoResponse.builder()
                .id(user.getId().toString())
                .externalId(user.getExternalId())
                .roles(List.of(user.getRole().name()))
                .name(user.getName())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
