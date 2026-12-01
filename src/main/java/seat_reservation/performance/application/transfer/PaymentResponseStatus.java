package seat_reservation.performance.application.transfer;

import seat_reservation.performance.domain.model.PaymentStatus;

public enum PaymentResponseStatus {

	SUCCEEDED,
	
	FAILED,
	
	PROCESSING;
	
	public static PaymentResponseStatus from(PaymentStatus status) {
		return switch (status) {
			case SUCCEEDED -> SUCCEEDED;
			case FAILED -> FAILED;
			case PENDING, UNKNOWN, MANUAL_REVIEW -> PROCESSING;
		};
	}
}
