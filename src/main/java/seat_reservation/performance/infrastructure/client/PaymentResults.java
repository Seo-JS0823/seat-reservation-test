package seat_reservation.performance.infrastructure.client;

import java.time.LocalDateTime;
import java.util.UUID;

import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.model.SeatHold;

public final class PaymentResults {

	public record PaymentStartResult(
			UUID paymentAttemptId,
			UUID currentHoldId,
			UUID userId,
			Long amount,
			LocalDateTime requestedAt
	) {
		public static PaymentStartResult start(PaymentAttempt pay, SeatHold hold) {
			return new PaymentStartResult(
					pay.getPaymentAttemptId(),
					hold.getHoldId(),
					hold.getUserId(),
					pay.getAmount(),
					pay.getRequestedAt()
			);
		}
		
		public PaymentConfirmCommand toConfirmCommand() {
			return new PaymentConfirmCommand(
					paymentAttemptId.toString(),
					amount
			);
		}
	}
}
