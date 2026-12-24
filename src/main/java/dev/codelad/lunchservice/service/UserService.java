package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.dto.response.UserInfoResponse;
import dev.codelad.lunchservice.dto.response.UserShortInfoResponse;
import dev.codelad.lunchservice.entity.User;
import dev.codelad.lunchservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Сервис для работы с пользователями.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    /**
     * Получить краткую информацию о пользователях с пагинацией.
     */
    public Page<UserShortInfoResponse> getShortListInfo(Pageable pageable) {
        return userRepository.findAll(pageable).map(UserShortInfoResponse::from);
    }

    /**
     * Получить полную информацию о пользователе по ID.
     */
    public UserInfoResponse getFullInfo(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден: " + id));
        return UserInfoResponse.from(user);
    }
}
