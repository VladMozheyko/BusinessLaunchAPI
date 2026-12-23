package dev.codelad.lunchservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.codelad.lunchservice.BaseIntegrationTest;
import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.entity.VenueSchedule;
import dev.codelad.lunchservice.enums.RoleType;
import dev.codelad.lunchservice.repository.LocationMemberRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
import dev.codelad.lunchservice.repository.VenueScheduleRepository;
import dev.codelad.lunchservice.util.TestJwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Интеграционные тесты для VenueProfileController.
 * Тестируют создание и обновление карточки заведения.
 */
@BaseIntegrationTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:lunch_service_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.cloud.openfeign.enabled=false",
        "notification.service.url=http://localhost:8082",
        "notification.service.api-key=test-key",
        "food.service.url=http://localhost:8086",
        "food.service.path=",
        "venue.service.url=http://localhost:8081",
        "venue.service.path=/api/v1/venues",
        "security.jwt.secret-key=eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHg=",
        "security.jwt.bar-auth-secret-key=eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXk=",
        "app.admin.bootstrap-email=admin@test.com",
        "api.base-url=http://localhost:8080",
        "app.cors.allowed-origins=http://localhost:8080",
        "app.venue.check-enabled=false",
        "pii.encryption.key=test-encryption-key-for-integration-tests-32"
})
class VenueProfileControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private VenueProfileRepository venueProfileRepository;

    @Autowired
    private VenueScheduleRepository venueScheduleRepository;

    @Autowired
    private LocationMemberRepository locationMemberRepository;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @BeforeEach
    void cleanUp() {
        locationMemberRepository.deleteAll();
        venueScheduleRepository.deleteAll();
        venueProfileRepository.deleteAll();
    }

    // ==================== УСПЕШНОЕ СОЗДАНИЕ КАРТОЧКИ ====================

    @Nested
    @DisplayName("Успешное создание карточки заведения")
    class SuccessfulCreation {

        @Test
        @DisplayName("BAR_OWNER может создать карточку заведения")
        void shouldCreateVenueProfileForBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            String request = """
                    {
                        "name": "Тестовый ланч",
                        "description": "Описание",
                        "schedules": [
                            {
                                "dayOfWeek": "MONDAY",
                                "working": true,
                                "startTime": "12:00:00",
                                "endTime": "17:00:00"
                            }
                        ]
                    }
                    """;

            // Создаём и получаем profileId из ответа
            String createResponse = mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Тестовый ланч"))
                    .andExpect(jsonPath("$.venueId").value(1))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            Long profileId = objectMapper.readTree(createResponse).get("id").asLong();

            // Проверка что карточка создана в БД
            assertThat(venueProfileRepository.findByVenueId(1L))
                    .isPresent()
                    .hasValueSatisfying(profile -> {
                        assertThat(profile.getVenueId()).isEqualTo(1L);
                        assertThat(profile.getName()).isEqualTo("Тестовый ланч");
                        assertThat(profile.getId()).isEqualTo(profileId);
                    });

            // Проверка что schedule создан
            assertThat(venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId))
                    .hasSize(1);
        }

        @Test
        @DisplayName("BREW_OWNER может создать карточку заведения")
        void shouldCreateVenueProfileForBrewOwner() throws Exception {
            String token = TestJwtUtil.generateBrewOwnerToken(1L);

            String request = """
                    {
                        "name": "Пивной ланч",
                        "description": "Ланч в пивоварне",
                        "schedules": [
                            {
                                "dayOfWeek": "MONDAY",
                                "working": true,
                                "startTime": "12:00:00",
                                "endTime": "17:00:00"
                            }
                        ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Пивной ланч"))
                    .andExpect(jsonPath("$.venueId").value(1));
        }

        @Test
        @DisplayName("venueId берётся из JWT")
        void shouldUseVenueIdFromJwt() throws Exception {
            // Создаём токен с venueId=1
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            // Отправляем запрос — venueId берётся из JWT, а не из тела запроса
            String request = """
                    {
                        "name": "Ланч из JWT",
                        "description": "Проверка venueId из JWT"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.venueId").value(1));

            // Проверяем что в БД venueId=1
            assertThat(venueProfileRepository.findByVenueId(1L))
                    .isPresent()
                    .hasValueSatisfying(profile ->
                            assertThat(profile.getVenueId()).isEqualTo(1L));
        }
    }

    // ==================== ОБНОВЛЕНИЕ КАРТОЧКИ ====================

    @Nested
    @DisplayName("Обновление карточки заведения")
    class UpdateVenueProfile {

        @Test
        @DisplayName("При повторном вызове карточка обновляется")
        void shouldUpdateExistingVenueProfile() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            // Первое создание
            String createRequest = """
                    {
                        "name": "Первоначальное название",
                        "description": "Первоначальное описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createRequest))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Первоначальное название"));

            Long profileId = venueProfileRepository.findByVenueId(1L).get().getId();

            // Обновление с теми же данными
            String updateRequest = """
                    {
                        "name": "Обновленное название",
                        "description": "Обновленное описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(updateRequest))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Обновленное название"));

            // Проверяем что ID остался тот же
            assertThat(venueProfileRepository.findById(profileId))
                    .isPresent()
                    .hasValueSatisfying(profile -> {
                        assertThat(profile.getId()).isEqualTo(profileId);
                        assertThat(profile.getName()).isEqualTo("Обновленное название");
                        assertThat(profile.getVenueId()).isEqualTo(1L);
                    });
        }

        @Test
        @DisplayName("Shedules обновляются: старые удаляются, новые добавляются")
        void shouldUpdateSchedules() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            // Создаём с понедельник и вторник
            String createRequest = """
                    {
                        "name": "Тест",
                        "schedules": [
                            {"dayOfWeek": "MONDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"},
                            {"dayOfWeek": "TUESDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"}
                        ]
                    }
                    """;

            // Создаём и получаем profileId из ответа
            String createResponse = mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createRequest))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            Long profileId = objectMapper.readTree(createResponse).get("id").asLong();

            List<VenueSchedule> schedules1 = venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId);
            assertThat(schedules1).hasSize(2);
            Long mondayId = schedules1.stream()
                    .filter(s -> s.getDayOfWeek() == VenueSchedule.DayOfWeek.MONDAY)
                    .findFirst().get().getId();

            // Обновляем только вторник
            String updateRequest = """
                    {
                        "name": "Тест",
                        "schedules": [
                            {"dayOfWeek": "TUESDAY", "working": true, "startTime": "13:00:00", "endTime": "18:00:00"}
                        ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(updateRequest))
                    .andExpect(status().isOk());

            List<VenueSchedule> schedules2 = venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId);
            assertThat(schedules2).hasSize(1);
            assertThat(schedules2.get(0).getDayOfWeek()).isEqualTo(VenueSchedule.DayOfWeek.TUESDAY);

            // Проверяем что понедельник удалён
            assertThat(venueScheduleRepository.findById(mondayId)).isEmpty();

            // Проверяем что вторник обновлён (не создан заново)
            VenueSchedule tuesday = venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId).get(0);
            assertThat(tuesday.getStartTime()).isEqualTo(java.time.LocalTime.of(13, 0));
            assertThat(tuesday.getEndTime()).isEqualTo(java.time.LocalTime.of(18, 0));
        }

        @Test
        @DisplayName("Shedules: новая создаётся, существующая обновляется, лишняя удаляется")
        void shouldAddUpdateAndDeleteSchedules() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            // Создаём понедельник, вторник, среду
            String createRequest = """
                    {
                        "name": "Тест",
                        "schedules": [
                            {"dayOfWeek": "MONDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"},
                            {"dayOfWeek": "TUESDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"},
                            {"dayOfWeek": "WEDNESDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"}
                        ]
                    }
                    """;

            // Получаем profileId из ответа
            String createResponse = mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createRequest))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            Long profileId = objectMapper.readTree(createResponse).get("id").asLong();

            List<VenueSchedule> schedules1 = venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId);
            assertThat(schedules1).hasSize(3);

            Long tuesdayId = schedules1.stream()
                    .filter(s -> s.getDayOfWeek() == VenueSchedule.DayOfWeek.TUESDAY)
                    .findFirst().get().getId();

            // Обновляем: понедельник (обновление), вторник (обновление), четверг (новое)
            String updateRequest = """
                    {
                        "name": "Тест",
                        "schedules": [
                            {"dayOfWeek": "MONDAY", "working": true, "startTime": "11:00:00", "endTime": "16:00:00"},
                            {"dayOfWeek": "TUESDAY", "working": true, "startTime": "11:00:00", "endTime": "16:00:00"},
                            {"dayOfWeek": "THURSDAY", "working": true, "startTime": "12:00:00", "endTime": "17:00:00"}
                        ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(updateRequest))
                    .andExpect(status().isOk());

            List<VenueSchedule> schedules2 = venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId);
            assertThat(schedules2).hasSize(3);

            // Среда удалена
            assertThat(venueScheduleRepository.findById(schedules1.stream()
                    .filter(s -> s.getDayOfWeek() == VenueSchedule.DayOfWeek.WEDNESDAY)
                    .findFirst().get().getId())).isEmpty();

            // Четверг создан
            assertThat(schedules2.stream()
                    .anyMatch(s -> s.getDayOfWeek() == VenueSchedule.DayOfWeek.THURSDAY)).isTrue();

            // Вторник обновлён (ID остался тот же)
            assertThat(venueScheduleRepository.findById(tuesdayId))
                    .isPresent()
                    .hasValueSatisfying(schedule -> {
                        assertThat(schedule.getDayOfWeek()).isEqualTo(VenueSchedule.DayOfWeek.TUESDAY);
                        assertThat(schedule.getStartTime()).isEqualTo(java.time.LocalTime.of(11, 0));
                    });
        }
    }

    // ==================== ОГРАНИЧЕНИЯ ДОСТУПА ====================

    @Nested
    @DisplayName("Ограничения доступа")
    class AccessRestrictions {

        @Test
        @DisplayName("Неавторизованный пользователь не может создать карточку")
        void shouldRejectUnauthorizedUser() throws Exception {
            String request = """
                    {
                        "name": "Тест",
                        "description": "Описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может создать карточку")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken("550e8400-e29b-41d4-a716-446655440000");

            String request = """
                    {
                        "name": "Тест",
                        "description": "Описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может создать карточку (это только для BAR/BREW OWNER)")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            String request = """
                    {
                        "name": "Тест",
                        "description": "Описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Барный админ не может создать карточку")
        void shouldRejectBarAdmin() throws Exception {
            // Создаём токен с user_type="admin" но без venue_id
            String token = TestJwtUtil.generateBarAuthToken("1001", "admin", null);

            String request = """
                    {
                        "name": "Тест",
                        "description": "Описание"
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isForbidden());
        }
    }

    // ==================== GET MY VENUE ====================

    @Nested
    @DisplayName("GET /my - Получение своей карточки")
    class GetMyVenue {

        @Test
        @DisplayName("Неавторизованный пользователь получает 401")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/lunch/venue/my"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь получает 403")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(get("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN получает 403")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(get("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER получает 200 и свою карточку")
        void shouldReturnVenueForBarOwner() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            String request = """
                    {
                        "name": "Барный ланч",
                        "description": "Ланч в баре",
                        "schedules": [
                            {
                                "dayOfWeek": "MONDAY",
                                "working": true,
                                "startTime": "12:00:00",
                                "endTime": "17:00:00"
                            }
                        ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk());

            // Получаем свою карточку
            mockMvc.perform(get("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Барный ланч"))
                    .andExpect(jsonPath("$.venueId").value(venueId));
        }

        @Test
        @DisplayName("BREW_OWNER получает 200 и свою карточку")
        void shouldReturnVenueForBrewOwner() throws Exception {
            Long venueId = 2L;
            String ownerToken = TestJwtUtil.generateBrewOwnerToken(venueId);

            // Создаём карточку
            String request = """
                    {
                        "name": "Пивоварня ланч",
                        "description": "Ланч в пивоварне",
                        "schedules": [
                            {
                                "dayOfWeek": "TUESDAY",
                                "working": true,
                                "startTime": "11:00:00",
                                "endTime": "18:00:00"
                            }
                        ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk());

            // Получаем свою карточку
            mockMvc.perform(get("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Пивоварня ланч"))
                    .andExpect(jsonPath("$.venueId").value(venueId));
        }
    }

    // ==================== DELETE VENUE PROFILE ====================

    @Nested
    @DisplayName("DELETE /my - Удаление своей карточки")
    class DeleteVenueProfile {

        private Long createVenueProfile(String token) throws Exception {
            String request = """
                    {
                        "name": "Удаляемая карточка",
                        "description": "Для тестов удаления",
                        "schedules": [
                            {
                                "dayOfWeek": "MONDAY",
                                "working": true,
                                "startTime": "12:00:00",
                                "endTime": "17:00:00"
                            },
                            {
                                "dayOfWeek": "WEDNESDAY",
                                "working": true,
                                "startTime": "12:00:00",
                                "endTime": "17:00:00"
                            }
                        ]
                    }
                    """;

            String response = mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            return objectMapper.readTree(response).get("venueId").asLong();
        }

        @Test
        @DisplayName("Неавторизованный пользователь получает 401")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(delete("/api/v1/lunch/venue/my"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь получает 403")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(delete("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER может удалить свою карточку (204)")
        void shouldAllowBarOwnerToDeleteOwnVenue() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);
            Long createdVenueId = createVenueProfile(ownerToken);

            // Убеждаемся, что карточка и schedules существуют
            assertThat(venueProfileRepository.findByVenueId(venueId)).isPresent();
            Long profileId = venueProfileRepository.findByVenueId(venueId).get().getId();
            assertThat(venueScheduleRepository.findByVenueProfileIdOrderByDayOfWeekAsc(profileId))
                    .hasSize(2);

            // Удаляем карточку
            mockMvc.perform(delete("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isNoContent());

            // Проверяем, что карточка удалена
            assertThat(venueProfileRepository.findByVenueId(venueId)).isEmpty();

            // Проверяем, что schedules удалены
            assertThat(venueProfileRepository.findById(profileId)).isEmpty();
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может удалить карточку (403)")
        void shouldRejectGlobalAdmin() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);
            String adminToken = TestJwtUtil.generateGlobalAdminToken();
            createVenueProfile(ownerToken);

            // GLOBAL_ADMIN не может удалить карточку
            mockMvc.perform(delete("/api/v1/lunch/venue/my")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isForbidden());

            // Проверяем, что карточка осталась
            assertThat(venueProfileRepository.findByVenueId(venueId)).isPresent();
        }
    }

    // ==================== GET MY VENUE MEMBERS ====================

    @Nested
    @DisplayName("GET /my/members - Получение участников своего заведения")
    class GetMyVenueMembers {

        @Test
        @DisplayName("Неавторизованный пользователь не может получить участников")
        void shouldRejectUnauthorizedGetMembers() throws Exception {
            mockMvc.perform(get("/api/v1/lunch/venue/my/members"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может получить участников")
        void shouldRejectRegularUserGetMembers() throws Exception {
            String token = TestJwtUtil.generateUserToken("550e8400-e29b-41d4-a716-446655440000");

            mockMvc.perform(get("/api/v1/lunch/venue/my/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может получить участников через /my/members")
        void shouldRejectGlobalAdminGetMembers() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(get("/api/v1/lunch/venue/my/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER может получить участников своего заведения")
        void shouldAllowBarOwnerGetMembers() throws Exception {
            Long venueId = 1L;
            String token = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            String createRequest = """
                    {
                        "name": "Карточка",
                        "description": "Описание"
                    }
                    """;
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createRequest))
                    .andExpect(status().isOk());

            // Получаем участников (пустой список)
            mockMvc.perform(get("/api/v1/lunch/venue/my/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("BREW_OWNER может получить участников своего заведения")
        void shouldAllowBrewOwnerGetMembers() throws Exception {
            Long venueId = 2L;
            String token = TestJwtUtil.generateBrewOwnerToken(venueId);

            // Создаём карточку
            String createRequest = """
                    {
                        "name": "Карточка",
                        "description": "Описание"
                    }
                    """;
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createRequest))
                    .andExpect(status().isOk());

            // Получаем участников
            mockMvc.perform(get("/api/v1/lunch/venue/my/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }
    }

    // ==================== ASSIGN MANAGER ====================

    @Nested
    @DisplayName("POST /manager - Назначение Manager (OWNER)")
    class AssignManager {

        @Test
        @DisplayName("Неавторизованный пользователь не может назначить Manager")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(post("/api/v1/lunch/venue/manager")
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может назначить Manager")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(post("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может назначить Manager через /venue/manager")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(post("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }
        void shouldAllowBarOwnerAssignManager() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            UUID targetUserId = UUID.randomUUID();
            mockMvc.perform(post("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + ownerToken)
                            .param("userId", targetUserId.toString()))
                    .andExpect(status().isOk());

            // Проверяем что Manager назначен
            List<LocationMember> managers = locationMemberRepository.findByVenueId(venueId);
            assertThat(managers)
                    .hasSize(1)
                    .allMatch(m -> m.getUserId().equals(targetUserId) && 
                                  m.getVenueId().equals(venueId) && 
                                  m.getRoleType() == RoleType.MANAGER);
        }
    }

    // ==================== ASSIGN EMPLOYEE ====================

    @Nested
    @DisplayName("POST /employee - Назначение Employee")
    class AssignEmployee {

        @Test
        @DisplayName("Неавторизованный пользователь не может назначить Employee")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(post("/api/v1/lunch/venue/employee")
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может назначить Employee")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(post("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может назначить Employee через /venue/employee")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(post("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER может назначить Employee")
        void shouldAllowBarOwnerAssignEmployee() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            UUID targetUserId = UUID.randomUUID();
            mockMvc.perform(post("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + ownerToken)
                            .param("userId", targetUserId.toString()))
                    .andExpect(status().isOk());

            // Проверяем что Employee назначен
            List<LocationMember> employees = locationMemberRepository.findByVenueId(venueId);
            assertThat(employees)
                    .hasSize(1)
                    .allMatch(m -> m.getUserId().equals(targetUserId) && 
                                  m.getVenueId().equals(venueId) && 
                                  m.getRoleType() == RoleType.EMPLOYEE);
        }

        @Test
        @DisplayName("BREW_OWNER может назначить Employee")
        void shouldAllowBrewOwnerAssignEmployee() throws Exception {
            Long venueId = 2L;
            String ownerToken = TestJwtUtil.generateBrewOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            UUID targetUserId = UUID.randomUUID();
            mockMvc.perform(post("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + ownerToken)
                            .param("userId", targetUserId.toString()))
                    .andExpect(status().isOk());

            // Проверяем что Employee назначен
            List<LocationMember> employees = locationMemberRepository.findByVenueId(venueId);
            assertThat(employees).hasSize(1);
        }
    }

    // ==================== REMOVE MANAGER ====================

    @Nested
    @DisplayName("DELETE /manager - Снятие Manager (OWNER)")
    class RemoveManager {

        @Test
        @DisplayName("Неавторизованный пользователь не может снять Manager")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(delete("/api/v1/lunch/venue/manager"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может снять Manager")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(delete("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может снять Manager через /venue/manager")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(delete("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER может снять Manager")
        void shouldAllowBarOwnerRemoveManager() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            mockMvc.perform(delete("/api/v1/lunch/venue/manager")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isNoContent());
        }
    }

    // ==================== REMOVE EMPLOYEE ====================

    @Nested
    @DisplayName("DELETE /employee - Снятие Employee")
    class RemoveEmployee {

        @Test
        @DisplayName("Неавторизованный пользователь не может снять Employee")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(delete("/api/v1/lunch/venue/employee"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может снять Employee")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(delete("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN не может снять Employee через /venue/employee")
        void shouldRejectGlobalAdmin() throws Exception {
            String token = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(delete("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER может снять Employee")
        void shouldAllowBarOwnerRemoveEmployee() throws Exception {
            Long venueId = 1L;
            String ownerToken = TestJwtUtil.generateBarOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            mockMvc.perform(delete("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("BREW_OWNER может снять Employee")
        void shouldAllowBrewOwnerRemoveEmployee() throws Exception {
            Long venueId = 2L;
            String ownerToken = TestJwtUtil.generateBrewOwnerToken(venueId);

            // Создаём карточку
            mockMvc.perform(post("/api/v1/lunch/venue")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Тест\", \"description\": \"Описание\"}"))
                    .andExpect(status().isOk());

            mockMvc.perform(delete("/api/v1/lunch/venue/employee")
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isNoContent());
        }
    }

}
