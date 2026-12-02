package seat_reservation.performance.application.transfer;

import java.time.LocalDateTime;
import java.util.UUID;

import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.model.ReservationStatus;

public record ReservationCancelResponse(
		UUID reservationId,
		ReservationStatus status,
		LocalDateTime cancelledAt
) {

	public static ReservationCancelResponse of(Reservation reservation) {
		return new ReservationCancelResponse(
				reservation.getReservationId(),
				reservation.getStatus(),
				reservation.getCancelledAt()
		);
	}
}
