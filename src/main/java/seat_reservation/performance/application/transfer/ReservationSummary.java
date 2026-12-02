package seat_reservation.performance.application.transfer;

import java.time.LocalDateTime;
import java.util.UUID;

import seat_reservation.performance.domain.model.PerformanceSession;
import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.model.ReservationStatus;
import seat_reservation.performance.domain.model.SeatGrade;

public record ReservationSummary(
		UUID reservationId,
		String performanceTitle,
		LocalDateTime sessionStartAt,
		Integer seatNumber,
		SeatGrade grade,
		Long price,
		ReservationStatus status,
		LocalDateTime confirmedAt
) {

	public static ReservationSummary of(Reservation reservation) {
		PerformanceSession session = reservation.getSeat().getSession();
		
		return new ReservationSummary(
				reservation.getReservationId(),
				session.getPerformance().getTitle(),
				session.getStartAt(),
				reservation.getSeatNumberSnapshot(),
				reservation.getGradeSnapshot(),
				reservation.getPriceSnapshot(),
				reservation.getStatus(),
				reservation.getConfirmedAt()
		);
	}
}
