package dev.codelad.lunchservice.entity;

import dev.codelad.lunchservice.enums.RoleType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Участник заведения — Manager или Employee.
 * <p>
 * Хранит пользователей, назначенных на конкретное заведение (venue) с определённой ролью.
 * Связывает пользователя с заведением и указывает, КТО его назначил.
 * <p>
 * Назначение происходит на заведение (venue), а не на конкретную бронь.
 * Manager/Employee видится на ВСЕХ бронях этого заведения.
 */
@Entity
@Table(name = "location_members", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"venue_id", "user_id"})
})
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LocationMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ID заведения (venue), на которое назначен пользователь */
    @Column(name = "venue_id", nullable = false)
    private Long venueId;

    /** UUID пользователя из Auth Service, которого назначили */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** Тип роли: MANAGER или EMPLOYEE */
    @Enumerated(EnumType.STRING)
    @Column(name = "role_type", nullable = false, length = 32)
    private RoleType roleType;

    /** UUID пользователя, который назначил (ссылка на users.external_id) */
    @Column(name = "assigned_by", nullable = false)
    private UUID assignedBy;

    /** Дата назначения */
    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;
}
