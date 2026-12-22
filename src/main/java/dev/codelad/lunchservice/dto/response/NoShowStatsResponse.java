package dev.codelad.lunchservice.dto.response;

import dev.codelad.lunchservice.entity.User;
import lombok.Data;

import java.util.List;
import java.util.UUID;

/**
 * Ответ со статистикой неявок пользователя.
 * <p>
 * Используется для возврата администраторам информации о:
 * - Общем койличестве неявок пользователя
 * - Списке бронирований со статусом NO_SHOW
 * <p>
 * ВАЖНО: Не содержит ПИ (phoneNumber, email) — только статистика.
 */
@Data
public class NoShowStatsResponse {

    private UUID userId;
    private Integer noShowCount;
    private List<LunchBookingNoShowResponse> noShowBookings;

    /**
     * Создать ответ из пользователя и его неявок.
     */
    public static NoShowStatsResponse from(User user, List<LunchBookingNoShowResponse> noShowBookings) {
        NoShowStatsResponse response = new NoShowStatsResponse();
        response.userId = user.getId();
        response.noShowCount = user.getNoShowCount();
        response.noShowBookings = noShowBookings;
        return response;
    }

    /**
     * Одна неявка (бронь со статусом NO_SHOW).
     */
    @Data
    public static class LunchBookingNoShowResponse {
        private UUID bookingId;
        private Long venueId;
        private String venueName;
        private java.time.LocalDate date;
        private java.time.LocalTime time;
        private Integer totalGuests;
        private java.time.Instant createdAt;

        public static LunchBookingNoShowResponse from(dev.codelad.lunchservice.entity.LunchBooking booking) {
            LunchBookingNoShowResponse response = new LunchBookingNoShowResponse();
            response.bookingId = booking.getId();
            response.venueId = booking.getVenue().getVenueId();
            response.venueName = booking.getVenue().getName();
            response.date = booking.getDate();
            response.time = booking.getTime();
            response.totalGuests = booking.getTotalGuests();
            response.createdAt = booking.getCreatedAt();
            return response;
        }
    }
}
