package seat_reservation.performance.domain.model;

import java.util.UUID;

import seat_reservation.performance.application.transfer.PaymentResponseStatus;

public record PaymentResponse(
		UUID paymentAttemptId,
		PaymentResponseStatus status,
		String failureCode
) {

	public static PaymentResponse of(PaymentAttempt attempt) {
		PaymentResponseStatus status = PaymentResponseStatus.from(attempt.getStatus());
		
		return new PaymentResponse(
				attempt.getPaymentAttemptId(),
				status,
				status == PaymentResponseStatus.FAILED
						? attempt.getFailureReason()
						: null
		);
	}
	
	public static PaymentResponse processing(UUID paymentAttemptId) {
		return new PaymentResponse(
				paymentAttemptId,
				PaymentResponseStatus.PROCESSING,
				null
		);
	}
}
