package seat_reservation.performance.application.transfer;

public record PaymentGatewayResult(
		PaymentOutcome outcome,
		String paymentKey,
		String failureCode
) {

	public static PaymentGatewayResult succeeded(String paymentKey) {
		return new PaymentGatewayResult(
				PaymentOutcome.SUCCEEDED,
				paymentKey,
				null
		);
	}

	public static PaymentGatewayResult failed(String failureCode) {
		return new PaymentGatewayResult(
				PaymentOutcome.FAILED,
				null,
				failureCode
		);
	}

	public static PaymentGatewayResult unknown() {
		return new PaymentGatewayResult(
				PaymentOutcome.UNKNOWN,
				null,
				null
		);
	}

}
