/**
 * Suppress для S2068 — константы с AUTH/TOKEN в имени содержат только описания API, не секреты.
 */
package dev.codelad.lunchservice.config.swagger;

/**
 * Константы тегов для Swagger/OpenAPI документации.
 * Теги разделены на две группы:
 * 1. Доменные теги — группировка по бизнес-доменам (Категории, Блюда, Комбо, Бронирование)
 * 2. Ролевые теги — группировка по ролям (GL, BAR_BREW_OWNER, LM, USER)
 * <p>
 * Каждый endpoint имеет оба тега: доменный и ролевой.
 * Это позволяет в Swagger UI фильтровать endpoints по доменам И по ролям одновременно.
 */
public final class ApiTags {

    private ApiTags() {}

    // ==================== ДОМЕННЫЕ ТЕГИ ====================

    /** Категории — управление категориями блюд */
    public static final String CATEGORIES = "\uD83D\uDCC1 Категории";

    /** Блюда — управление блюдами в категориях */
    public static final String DISHES = "\uD83D\uDCC1 Блюда";

    /** Комбо — управление комбо-наборами */
    public static final String COMBOS = "\uD83D\uDCC1 Комбо";

    /** Бронирование ланчей — создание и управление бронированиями бизнес-ланчей */
    public static final String LUNCH_BOOKINGS = "\uD83D\uDCC1 Бронирование ланчей";

    /** Карточки заведений — управление карточками бизнес-ланчей */
    public static final String VENUE_PROFILES = "\uD83D\uDCC1 Карточки заведений";

    /** Синхронизация с Food Service — управление синхронизацией категорий и блюд из кассового аппарата */
    public static final String FOOD_SYNC = "\uD83D\uDD04 Синхронизация Food Service";

    /** Аутентификация — получение JWT-токенов (только Dev/Local) */
    public static final String AUTH = "\uD83D\uDD10 Аутентификация тестовая";

    /** Настройки заведения — управление параметрами заведения (no-show grace period и др.) */
    public static final String VENUE_SETTINGS = "\u2699\uFE0F Настройки заведения";

    /** Управление персональными данными пользователя — удаление, получение данных (152-ФЗ) */
    public static final String USER_DATA = "\uD83D\uDC64 Управление персональными данными";

    /** Пользователи — управление пользователями системы */
    public static final String USERS = "\uD83D\uDC65 Пользователи";

    public static final String ADMIN = "\uD83D\uDC64 Админские контроллеры";

    // ==================== РОЛЕВЫЕ ТЕГИ ====================

    /** Глобальный администратор (GL) — полный доступ ко всем ресурсам */
    public static final String GLOBAL_ADMIN = "\uD83D\uDED1 Глобальный админ (GL)";

    /** Владелец бара / пивоварни (BAR_OWNER / BREW_OWNER) — управление своим заведением */
    public static final String BAR_BREW_OWNER = "\uD83D\uDED1 Владелец бара / пивоварни (BAR_OWNER / BREW_OWNER)";

    /** Локальный менеджер (LM) — управление конкретной локацией */
    public static final String LOCATION_MANAGER = "\uD83D\uDED1 Локальный менеджер (LM)";

    /** Пользователь (USER) — авторизованный пользователь */
    public static final String USER = "\uD83D\uDED1 Пользователь (USER)";

    /** Сотрудник (EMPLOYEE) — сотрудник конкретного заведения */
    public static final String EMPLOYEE = "\uD83D\uDED1 Сотрудник (EMPLOYEE)";

    // ==================== ОПИСАНИЯ ТЕГОВ ====================

    /** API для управления категориями блюд в заведении (создание, переключение видимости, физическое удаление) */
    public static final String CATEGORIES_DESC = "API для управления категориями блюд в заведении (создание, переключение видимости, физическое удаление)";

    /** API для управления блюдами в категориях (создание, обновление, изменение доступности, бесплатные дополнения, удаление) */
    public static final String DISHES_DESC = "API для управления блюдами в категориях (создание, обновление, изменение доступности, бесплатные дополнения, удаление)";

    /** API для управления комбо-наборами (создание, изменение активности, обновление параметров, удаление) */
    public static final String COMBOS_DESC = "API для управления комбо-наборами (создание, изменение активности, обновление параметров, удаление)";

    /** API для бронирования бизнес-ланчей (создание бронирования, управление заказами) */
    public static final String LUNCH_BOOKINGS_DESC = "API для бронирования бизнес-ланчей (создание бронирования, управление заказами)";

    /** API для управления карточками заведений (создание, обновление, расписание работы, логотип) */
    public static final String VENUE_PROFILES_DESC = "API для управления карточками заведений (создание, обновление, расписание работы, логотип)";

    /** API для синхронизации данных из Food Service (категории, блюда, логотип) — scheduled, lazy и manual sync */
    public static final String FOOD_SYNC_DESC = "API для синхронизации данных из Food Service (категории, блюда, логотип) — scheduled, lazy и manual sync";

    /** Тестовая аутентификация для Dev/Local профилей. Эмулирует Auth Service и Bar Auth Service. Не используется в Production */
    @SuppressWarnings("squid:S2068")
    public static final String AUTH_DESC = "Тестовая аутентификация для Dev/Local профилей. Эмулирует Auth Service и Bar Auth Service. Не используется в Production";

    /** API для управления настройками заведения (no-show grace period и др.) */
    public static final String VENUE_SETTINGS_DESC = "API для управления настройками заведения (период ожидания no-show и другие параметры)";

    /** API для работы с пользователями системы (пагинированный список, получение информации по ID) */
    public static final String USERS_DESC = "API для работы с пользователями системы (пагинированный список, получение информации по ID)";

    /** Все методы для глобального администратора (полный доступ ко всем ресурсам системы) */
    public static final String GLOBAL_ADMIN_DESC = "Все методы для глобального администратора (полный доступ ко всем ресурсам системы)";

    /** Все методы для владельца бара / пивоварни (управление своим заведением) */
    public static final String BAR_BREW_OWNER_DESC = "Все методы для владельца бара / пивоварни (управление своим ��аведением)";

    /** Все методы для локального менеджера (управление конкретной локацией) */
    public static final String LOCATION_MANAGER_DESC = "Все методы для локального менеджера (управление конкретной локацией)";

    /** Все методы для авторизованного пользователя (базовый доступ к ресурсам) */
    public static final String USER_DESC = "Все методы для авторизованного пользователя (базовый доступ к ресурсам)";

    public static final String ADMIN_DESC = "Методы управления для администратора";
}
