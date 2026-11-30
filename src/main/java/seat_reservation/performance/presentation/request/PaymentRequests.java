package seat_reservation.performance.presentation.request;

import java.util.UUID;

public class PaymentRequests {

	public record PaymentStartRequest(UUID holdId, UUID userId) {
		
	}
}
