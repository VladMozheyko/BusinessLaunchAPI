package dev.codelad.lunchservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Карточка заведения (Venue Profile).
 * Главная сущность, к которой привязываются все данные.
 * 
 * Создаётся автоматически при первом входе BAR_OWNER/BREW_OWNER:
 * - venueId — из Bar Auth JWT (bar_id/brew_id)
 * - name, description, logoUrl — заполняет пользователь позже
 * 
 * К одному VenueProfile могут быть привязаны несколько пользователей:
 * - BAR_OWNER (владелец бара)
 * - BREW_OWNER (владелец пивоварни)
 * - GLOBAL_ADMIN (глобальный администратор)
 * - LOCATION_MANAGER (локальный менеджер)
 */
@Entity
@Table(name = "venue_profiles")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VenueProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(updatable = false, nullable = false)
    private Long id;

    /**
     * ID заведения из Bar Auth (bar_id или brew_id).
     * Уникальный идентификатор заведения в Bar Auth системе.
     */
    @Column(name = "venue_id", nullable = false, unique = true)
    private Long venueId;

    /**
     * Название заведения (заполняет пользователь).
     */
    @Column(name = "name")
    private String name;

    /**
     * Описание заведения (заполняет пользователь).
     */
    @Column(length = 2000)
    private String description;

    /**
     * URL логотипа заведения (заполняет пользователь).
     */
    @Column(name = "logo_url")
    private String logoUrl;

    /**
     * Бронирования этого заведения.
     */
    @OneToMany(mappedBy = "venue", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<LunchBooking> bookings = new ArrayList<>();

    /**
     * Расписание работы заведения.
     */
    @OneToMany(mappedBy = "venueProfile", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<VenueSchedule> schedules = new ArrayList<>();

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void addSchedule(VenueSchedule schedule) {
        schedules.add(schedule);
        schedule.setVenueProfile(this);
    }

    public void removeSchedule(VenueSchedule schedule) {
        schedules.remove(schedule);
        schedule.setVenueProfile(null);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        VenueProfile that = (VenueProfile) o;
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
