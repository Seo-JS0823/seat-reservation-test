package seat_reservation.performance.domain.model;

import java.util.Set;

import seat_reservation.global.domain.StateTransition;
import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.CommonError;

public enum ReservationStatus implements StateTransition<ReservationStatus> {
	CONFIRMED,
	
	CANCELLED
	;

	@Override
	public Set<ReservationStatus> allowedNextStatuses() {
		return switch (this) {
			case CONFIRMED -> Set.of();
			case CANCELLED -> Set.of(CONFIRMED);
		};
	}

	@Override
	public RuntimeException invalidTransitionException() {
		return new BusinessException(CommonError.INTERNAL_SERVER_ERROR);
	}
}
