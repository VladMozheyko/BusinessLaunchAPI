package dev.codelad.lunchservice.controller;

import dev.codelad.lunchservice.BaseIntegrationTest;
import dev.codelad.lunchservice.entity.LocationMember;
import dev.codelad.lunchservice.enums.RoleType;
import dev.codelad.lunchservice.repository.LocationMemberRepository;
import dev.codelad.lunchservice.repository.VenueProfileRepository;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Интеграционные тесты для AdminController.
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
class AdminControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private LocationMemberRepository locationMemberRepository;

    @Autowired
    private VenueProfileRepository venueProfileRepository;

    private MockMvc mockMvc;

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
        venueProfileRepository.deleteAll();
    }

    // ==================== GET VENUE MEMBERS ====================

    @Nested
    @DisplayName("GET /admin/venue/{venueId}/members - Получение участников заведения")
    class GetVenueMembers {

        @Test
        @DisplayName("Неавторизованный пользователь не может получить участников")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/admin/venue/1/members"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может получить участников")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(get("/api/v1/admin/venue/1/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER не может получить участников через /admin/venue/{venueId}/members")
        void shouldRejectBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            mockMvc.perform(get("/api/v1/admin/venue/1/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BREW_OWNER не может получить участников через /admin/venue/{venueId}/members")
        void shouldRejectBrewOwner() throws Exception {
            String token = TestJwtUtil.generateBrewOwnerToken(1L);

            mockMvc.perform(get("/api/v1/admin/venue/1/members")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может получить участников любого заведения")
        void shouldAllowGlobalAdminGetMembers() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();

            // GLOBAL_ADMIN получает участников (пустой список)
            mockMvc.perform(get("/api/v1/admin/venue/1/members")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может получить участников по любому venueId")
        void shouldAllowGlobalAdminGetMembersForAnyVenue() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();

            // Получаем участников для разных venueId
            for (Long venueId : List.of(1L, 100L, 999L)) {
                mockMvc.perform(get("/api/v1/admin/venue/{venueId}/members", venueId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$").isEmpty());
            }
        }
    }

    // ==================== ASSIGN/MANAGE MANAGER ====================

    @Nested
    @DisplayName("POST /admin/venue/{venueId}/manager - Назначение Manager")
    class AssignManager {

        @Test
        @DisplayName("Неавторизованный пользователь не может назначить Manager")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(post("/api/v1/admin/venue/1/manager")
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может назначить Manager")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(post("/api/v1/admin/venue/1/manager")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER не может назначить Manager через /admin")
        void shouldRejectBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            mockMvc.perform(post("/api/v1/admin/venue/1/manager")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может назначить Manager")
        void shouldAllowGlobalAdminAssignManager() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();
            UUID targetUserId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/admin/venue/1/manager")
                            .header("Authorization", "Bearer " + adminToken)
                            .param("userId", targetUserId.toString()))
                    .andExpect(status().isOk());

            // Проверяем что Manager назначен
            List<LocationMember> managers = locationMemberRepository.findByVenueId(1L);
            assertThat(managers)
                    .hasSize(1)
                    .allMatch(m -> m.getUserId().equals(targetUserId) && 
                                  m.getVenueId().equals(1L) && 
                                  m.getRoleType() == RoleType.MANAGER);
        }
    }

    // ==================== ASSIGN/MANAGE EMPLOYEE ====================

    @Nested
    @DisplayName("POST /admin/venue/{venueId}/employee - Назначение Employee")
    class AssignEmployee {

        @Test
        @DisplayName("Неавторизованный пользователь не может назначить Employee")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(post("/api/v1/admin/venue/1/employee")
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Обычный пользователь не может назначить Employee")
        void shouldRejectRegularUser() throws Exception {
            String token = TestJwtUtil.generateUserToken(UUID.randomUUID().toString());

            mockMvc.perform(post("/api/v1/admin/venue/1/employee")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("BAR_OWNER не может назначить Employee через /admin")
        void shouldRejectBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            mockMvc.perform(post("/api/v1/admin/venue/1/employee")
                            .header("Authorization", "Bearer " + token)
                            .param("userId", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может назначить Employee")
        void shouldAllowGlobalAdminAssignEmployee() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();
            UUID targetUserId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/admin/venue/1/employee")
                            .header("Authorization", "Bearer " + adminToken)
                            .param("userId", targetUserId.toString()))
                    .andExpect(status().isOk());

            // Проверяем что Employee назначен
            List<LocationMember> employees = locationMemberRepository.findByVenueId(1L);
            assertThat(employees)
                    .hasSize(1)
                    .allMatch(m -> m.getUserId().equals(targetUserId) && 
                                  m.getVenueId().equals(1L) && 
                                  m.getRoleType() == RoleType.EMPLOYEE);
        }
    }

    // ==================== REMOVE MANAGER ====================

    @Nested
    @DisplayName("DELETE /admin/venue/{venueId}/manager - Снятие Manager")
    class RemoveManager {

        @Test
        @DisplayName("Неавторизованный пользователь не может снять Manager")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(delete("/api/v1/admin/venue/1/manager"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("BAR_OWNER не может снять Manager через /admin")
        void shouldRejectBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            mockMvc.perform(delete("/api/v1/admin/venue/1/manager")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может снять Manager")
        void shouldAllowGlobalAdminRemoveManager() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(delete("/api/v1/admin/venue/1/manager")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isNoContent());
        }
    }

    // ==================== REMOVE EMPLOYEE ====================

    @Nested
    @DisplayName("DELETE /admin/venue/{venueId}/employee - Снятие Employee")
    class RemoveEmployee {

        @Test
        @DisplayName("Неавторизованный пользователь не может снять Employee")
        void shouldRejectUnauthorized() throws Exception {
            mockMvc.perform(delete("/api/v1/admin/venue/1/employee"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("BAR_OWNER не может снять Employee через /admin")
        void shouldRejectBarOwner() throws Exception {
            String token = TestJwtUtil.generateBarOwnerToken(1L);

            mockMvc.perform(delete("/api/v1/admin/venue/1/employee")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GLOBAL_ADMIN может снять Employee")
        void shouldAllowGlobalAdminRemoveEmployee() throws Exception {
            String adminToken = TestJwtUtil.generateGlobalAdminToken();

            mockMvc.perform(delete("/api/v1/admin/venue/1/employee")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isNoContent());
        }
    }

}
