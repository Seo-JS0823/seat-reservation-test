package seat_reservation.performance.domain.exception;

import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.ErrorCode;

public class PaymentException extends BusinessException {

	public PaymentException(ErrorCode error) {
		super(error);
	}
	
	public PaymentException(ErrorCode error, Throwable cause) {
		super(error, cause);
	}

}
