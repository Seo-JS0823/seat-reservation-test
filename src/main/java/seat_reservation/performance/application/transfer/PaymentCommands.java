package seat_reservation.performance.application.transfer;

public final class PaymentCommands {

	public record PaymentConfirmCommand(
			String orderId,
			Long amount
	) {}
}
