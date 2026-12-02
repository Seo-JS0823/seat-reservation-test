package seat_reservation.performance.domain.exception;

import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.ErrorCode;

public class ReservationException extends BusinessException {

	public ReservationException(ErrorCode error) {
		super(error);
	}
	
	public ReservationException(ErrorCode error, Throwable cause) {
		super(error, cause);
	}

}
