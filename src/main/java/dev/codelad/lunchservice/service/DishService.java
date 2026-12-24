package dev.codelad.lunchservice.service;

import dev.codelad.lunchservice.dto.request.CreateDishRequest;
import dev.codelad.lunchservice.dto.request.UpdateDishRequest;
import dev.codelad.lunchservice.dto.request.UpdateFreeAddonRequest;
import dev.codelad.lunchservice.dto.response.DishResponse;
import dev.codelad.lunchservice.entity.Category;
import dev.codelad.lunchservice.entity.Dish;
import dev.codelad.lunchservice.entity.VenueProfile;
import dev.codelad.lunchservice.enums.DishType;
import dev.codelad.lunchservice.exception.DishNotFoundException;
import dev.codelad.lunchservice.exception.ResourceNotFoundException;
import dev.codelad.lunchservice.exception.ValidationException;
import dev.codelad.lunchservice.repository.CategoryRepository;
import dev.codelad.lunchservice.repository.DishRepository;
import dev.codelad.lunchservice.repository.LunchBookingRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DishService {

    private final DishRepository dishRepository;
    private final CategoryRepository categoryRepository;
    private final LunchBookingRepository lunchBookingRepository;
    private final VenueProfileRepository venueProfileRepository;

    /**
     * Создать блюдо в категории. Проверяет, что категория принадлежит заведению пользователя.
     */
    @Transactional
    public Dish createDish(CreateDishRequest request, Long venueId) {
        // Проверка существования категории
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Категория с ID " + request.getCategoryId() + " не найдена"));

        // Проверяем, что категория принадлежит заведению пользователя
        if (!category.getVenueProfile().getVenueId().equals(venueId)) {
            throw new ValidationException("Категория не принадлежит вашему заведению");
        }

        // Проверяем уникальность названия блюда в категории
        boolean exists = dishRepository.existsByNameAndCategoryId(
                request.getName(), category.getId());
        if (exists) {
            throw new ValidationException(
                    "Блюдо с названием '" + request.getName() + "' уже существует в этой категории");
        }

        Dish dish = Dish.builder()
                .category(category)
                .name(request.getName())
                .weight(request.getWeight())
                .weightUnit(request.getWeightUnit())
                .price(request.getPrice())
                .isAvailable(request.getIsAvailable() != null && request.getIsAvailable())
                .quantity(request.getQuantity())
                .isFreeAddon(request.getIsFreeAddon() != null && request.getIsFreeAddon())
                .active(true)
                .dishType(request.getDishType() != null ? request.getDishType() : DishType.MAIN)
                .build();

        return dishRepository.save(dish);
    }

    /**
     * Получить все активные блюда для категории.
     */
    @Transactional(readOnly = true)
    public List<DishResponse> findByCategoryId(Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResourceNotFoundException(
                    "Категория с ID " + categoryId + " не найдена");
        }

        List<Dish> dishes = dishRepository.findByCategoryIdActive(categoryId);
        return dishes.stream()
                .map(DishResponse::from)
                .toList();
    }

    /**
     * Получить venueId блюда через категорию.
     */
    private Long getDishVenueId(Dish dish) {
        return dish.getCategory().getVenueProfile().getVenueId();
    }

    /**
     * Получить все активные блюда для заведения (через категории).
     */
    @Transactional(readOnly = true)
    public List<DishResponse> findByVenueId(Long venueId) {
        VenueProfile venueProfile = venueProfileRepository.findByVenueId(venueId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Заведение с ID: " + venueId + " не найдено"));
        
        List<Dish> dishes = dishRepository.findByVenueProfileActive(venueProfile);
        return dishes.stream()
                .map(DishResponse::from)
                .toList();
    }

    @Transactional
    public Dish updateDish(UUID dishId, UpdateDishRequest request, Long expectedVenueId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        // Проверка что блюдо принадлежит заведению пользователя
        Long dishVenueId = getDishVenueId(dish);
        if (!dishVenueId.equals(expectedVenueId)) {
            throw new ValidationException("Блюдо не принадлежит вашему заведению");
        }

        boolean hasActiveOrders = lunchBookingRepository.existsByDishIdAndActiveOrders(dishId);

        // Проверка изменения dishType при активных заказах
        if (request.getDishType() != null && !request.getDishType().equals(dish.getDishType())) {
            if (hasActiveOrders) {
                throw new ValidationException(
                        "Нельзя изменить тип блюда: есть активные бронирования. " +
                        "Сначала завершите заказы или установите блюдо неактивным.");
            }
            dish.setDishType(request.getDishType());
        }

        if (hasActiveOrders) {
            throw new ValidationException(
                    "Нельзя изменить блюдо: есть активные бронирования. " +
                    "Доступно только изменение статуса (доступен/недоступен)." +
                    " После завершения заказов можно будет изменить название, вес и другие параметры.");
        }

        if (request.getWeight() != null) {
            dish.setWeight(request.getWeight());
        }
        if (request.getWeightUnit() != null) {
            dish.setWeightUnit(request.getWeightUnit());
        }
        if (request.getPrice() != null) {
            dish.setPrice(request.getPrice());
        }
        if (request.getQuantity() != null) {
            dish.setQuantity(request.getQuantity());
        }

        log.info("[DISH_UPDATE] Блюдо {} обновлено", dishId);
        return dishRepository.save(dish);
    }

    /**
     * Переключить доступность блюда (toggle).
     */
    @Transactional
    public Dish toggleAvailability(UUID dishId, Long expectedVenueId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        // Проверка что блюдо принадлежит заведению пользователя
        Long dishVenueId = getDishVenueId(dish);
        if (!dishVenueId.equals(expectedVenueId)) {
            throw new ValidationException("Блюдо не принадлежит вашему заведению");
        }

        boolean previousValue = dish.isAvailable();
        dish.setAvailable(!previousValue);

        log.info("[DISH_TOGGLE_AVAILABILITY] Блюдо {} переключено: {} -> {}",
                dishId, previousValue, !previousValue);

        return dishRepository.save(dish);
    }

    @Transactional
    public Dish updateFreeAddon(UUID dishId, UpdateFreeAddonRequest request) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        boolean previousValue = dish.isFreeAddon();
        dish.setFreeAddon(request.getIsFreeAddon() != null && request.getIsFreeAddon());

        log.info("[DISH_UPDATE_FREE_ADDON] Блюдо {} изменено: isFreeAddon {} -> {}",
                dishId, previousValue, request.getIsFreeAddon() != null && request.getIsFreeAddon());

        return dishRepository.save(dish);
    }

    /**
     * Переключить free addon (toggle).
     */
    @Transactional
    public Dish toggleFreeAddon(UUID dishId, Long expectedVenueId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        // Проверка что блюдо принадлежит заведению пользователя
        Long dishVenueId = getDishVenueId(dish);
        if (!dishVenueId.equals(expectedVenueId)) {
            throw new ValidationException("Блюдо не принадлежит вашему заведению");
        }

        boolean previousValue = dish.isFreeAddon();
        dish.setFreeAddon(!previousValue);

        log.info("[DISH_TOGGLE_FREE_ADDON] Блюдо {} переключено: {} -> {}",
                dishId, previousValue, !previousValue);

        return dishRepository.save(dish);
    }

    /**
     * Скрыть блюдо (мягкое удаление).
     */
    @Transactional
    public void hideDish(UUID dishId, Long expectedVenueId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        // Проверка что блюдо принадлежит заведению пользователя
        Long dishVenueId = getDishVenueId(dish);
        if (!dishVenueId.equals(expectedVenueId)) {
            throw new ValidationException("Блюдо не принадлежит вашему заведению");
        }

        dish.setActive(false);
        dishRepository.save(dish);
        log.info("[DISH_HIDDEN] Блюдо {} скрыто", dishId);
    }

    /**
     * Физическое удаление блюда (только GLOBAL_ADMIN).
     */
    @Transactional
    public void hardDeleteDish(UUID dishId, Long expectedVenueId) {
        Dish dish = dishRepository.findById(dishId)
                .orElseThrow(() -> new DishNotFoundException(
                        noIdMessage(dishId)));

        // Проверка что блюдо принадлежит заведению пользователя
        Long dishVenueId = getDishVenueId(dish);
        if (!dishVenueId.equals(expectedVenueId)) {
            throw new ValidationException("Блюдо не принадлежит вашему заведению");
        }

        if (!dish.getActive()) {
            throw new ValidationException(
                    "Нельзя физически удалить скрытое блюдо. Используйте soft delete.");
        }

        if (lunchBookingRepository.existsByDishIdAndActiveOrders(dishId)) {
            throw new ValidationException(
                    "Нельзя физически удалить блюдо с активными заказами.");
        }

        dishRepository.delete(dish);
        log.info("[DISH_HARD_DELETED] Блюдо {} физически удалено", dishId);
    }

    @Transactional
    public void deleteDish(UUID dishId, Long expectedVenueId) {
        hideDish(dishId, expectedVenueId);
    }

    private static String noIdMessage(UUID dishId) {
        return "Блюдо с ID " + dishId + " не найдено";
    }
}
