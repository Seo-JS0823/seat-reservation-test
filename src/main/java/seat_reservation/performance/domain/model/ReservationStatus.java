package seat_reservation.performance.domain.model;

import java.util.Set;

import seat_reservation.global.domain.StateTransition;
import seat_reservation.performance.domain.exception.ReservationError;
import seat_reservation.performance.domain.exception.ReservationException;

public enum ReservationStatus implements StateTransition<ReservationStatus> {
	CONFIRMED,
	
	CANCELLED
	;

	@Override
	public Set<ReservationStatus> allowedNextStatuses() {
		return switch (this) {
			case CONFIRMED -> Set.of(CANCELLED);
			case CANCELLED -> Set.of();
		};
	}

	@Override
	public RuntimeException invalidTransitionException() {
		return new ReservationException(ReservationError.INVALID_RESERVATION_STATE);
	}
}
