package seat_reservation.performance.infrastructure.client;

import java.time.LocalDateTime;

public record PaymentConfirmResponse(
		String paymentKey,
		String orderId,
		Long amount,
		String status,
		String failureCode,
		LocalDateTime processedAt
) {

}
