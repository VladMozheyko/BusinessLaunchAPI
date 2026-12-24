package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.dto.request.CreateComboRequest;
import dev.codelad.lunchservice.dto.request.UpdateComboRequest;
import dev.codelad.lunchservice.dto.response.ComboFullResponse;
import dev.codelad.lunchservice.dto.response.ComboResponse;
import dev.codelad.lunchservice.entity.Category;
import dev.codelad.lunchservice.entity.Combo;
import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.entity.VenueProfile;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.exception.ValidationException;
import dev.codelad.lunchservice.repository.CategoryRepository;
import dev.codelad.lunchservice.repository.ComboRepository;
import dev.codelad.lunchservice.repository.DishRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ComboService {

    private final ComboRepository comboRepository;
    private final CategoryRepository categoryRepository;
    private final DishRepository dishRepository;
    private final VenueProfileRepository venueProfileRepository;

    @Transactional
    public Combo createCombo(CreateComboRequest request, VenueProfile venueProfile) {
        // Загружаем категории по ID
        List<Category> categories = categoryRepository.findAllById(request.getCategoryIds());
        
        if (categories.size() != request.getCategoryIds().size()) {
            List<Long> foundIds = categories.stream().map(Category::getId).toList();
            List<Long> missingIds = request.getCategoryIds().stream()
                    .filter(id -> !foundIds.contains(id))
                    .toList();
            throw new ResourceNotFoundException(
                    "Категории не найдены: " + missingIds);
        }

        // Загружаем бесплатные дополнения (если указаны)
        List<Dish> freeAddons = new ArrayList<>();
        if (request.getFreeAddonDishIds() != null && !request.getFreeAddonDishIds().isEmpty()) {
            freeAddons = dishRepository.findAllById(request.getFreeAddonDishIds());
            
            if (freeAddons.size() != request.getFreeAddonDishIds().size()) {
                List<UUID> foundIds = freeAddons.stream().map(Dish::getId).toList();
                List<UUID> missingIds = request.getFreeAddonDishIds().stream()
                        .filter(id -> !foundIds.contains(id))
                        .toList();
                throw new ResourceNotFoundException(
                        "Бесплатные дополнения не найдены: " + missingIds);
            }
        }

        Combo combo = Combo.builder()
                .venueProfile(venueProfile)
                .name(request.getName())
                .price(request.getPrice())
                .dailyLimit(request.getDailyLimit())
                .isActive(request.getIsActive() != null && request.getIsActive())
                .hidden(false)
                .categories(categories)
                .freeAddons(freeAddons)
                .build();

        return comboRepository.save(combo);
    }

    /**
     * Получить все активные (не скрытые) комбо для профиля заведения.
     */
    @Transactional(readOnly = true)
    public List<ComboResponse> findByVenueProfile(VenueProfile venueProfile) {
        List<Combo> combos = comboRepository.findByVenueProfileAndHiddenFalse(venueProfile);
        return combos.stream()
                .map(ComboResponse::from)
                .toList();
    }

    /**
     * Получить все активные комбо с деталями (категории, блюда, дополнения).
     * Для публичного доступа.
     */
    @Transactional(readOnly = true)
    public List<ComboFullResponse> findAllWithDetails() {
        List<Combo> combos = comboRepository.findAll().stream()
                .filter(c -> !c.getHidden())
                .toList();
        return combos.stream()
                .map(ComboFullResponse::from)
                .toList();
    }

    /**
     * Получить одно комбо с деталями по ID.
     * Для публичного доступа.
     */
    @Transactional(readOnly = true)
    public ComboFullResponse findByIdWithDetails(Long comboId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Комбо с ID " + comboId + " не найдено"));
        return ComboFullResponse.from(combo);
    }

    /**
     * Переключить активность комбо (toggle).
     * Комбо должно принадлежать указанному заведению.
     */
    @Transactional
    public Combo toggleComboStatus(Long comboId, Long venueId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Комбо с ID " + comboId + " не найдено"));

        // Проверка что комбо принадлежит заведению пользователя
        Long comboVenueId = combo.getVenueProfile().getVenueId();
        if (!comboVenueId.equals(venueId)) {
            throw new ValidationException("Комбо не принадлежит вашему заведению");
        }

        boolean previousValue = combo.isActive();
        combo.setActive(!previousValue);

        log.info("[COMBO_TOGGLE_STATUS] Комбо {} переключено: {} -> {}",
                comboId, previousValue, !previousValue);

        return comboRepository.save(combo);
    }

    /**
     * Скрыть комбо (мягкое удаление).
     * Блокирует удаление, если есть активные заказы.
     */
    @Transactional
    public void hideCombo(Long comboId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Комбо с ID " + comboId + " не найдено"));

        if (comboRepository.existsActiveOrders(comboId)) {
            throw new ValidationException(
                    "Нельзя скрыть комбо с активными заказами. Установите isActive=false и дождитесь выполнения заказов.");
        }

        combo.setHidden(true);
        comboRepository.save(combo);
        log.info("[COMBO_HIDDEN] Комбо {} скрыто", comboId);
    }

    /**
     * Физическое удаление комбо (только GLOBAL_ADMIN).
     */
    @Transactional
    public void hardDeleteCombo(Long comboId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Комбо с ID " + comboId + " не найдено"));

        if (combo.getHidden()) {
            throw new ValidationException(
                    "Нельзя физически удалить скрытое комбо. Используйте soft delete.");
        }

        if (comboRepository.existsActiveOrders(comboId)) {
            throw new ValidationException(
                    "Нельзя физически удалить комбо с активными заказами.");
        }

        comboRepository.delete(combo);
        log.info("[COMBO_HARD_DELETED] Комбо {} физически удалено", comboId);
    }

    /**
     * Обновить параметры комбо (название, цена, дневной лимит).
     * Комбо должно принадлежать указанному заведению.
     */
    @Transactional
    public Combo updateCombo(Long comboId, UpdateComboRequest request, Long venueId) {
        Combo combo = comboRepository.findById(comboId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Комбо с ID " + comboId + " не найдено"));

        // Проверка что комбо принадлежит заведению пользователя
        Long comboVenueId = combo.getVenueProfile().getVenueId();
        if (!comboVenueId.equals(venueId)) {
            throw new ValidationException("Комбо не принадлежит вашему заведению");
        }

        if (request.getName() != null) {
            combo.setName(request.getName());
        }
        if (request.getPrice() != null) {
            combo.setPrice(request.getPrice());
        }
        if (request.getDailyLimit() != null) {
            combo.setDailyLimit(request.getDailyLimit());
        }

        log.info("[COMBO_UPDATE] Комбо {} обновлено", comboId);
        return comboRepository.save(combo);
    }

    /**
     * Удалить комбо по ID (soft delete по умолчанию).
     */
    @Transactional
    public void deleteCombo(Long comboId) {
        hideCombo(comboId);
    }
}
