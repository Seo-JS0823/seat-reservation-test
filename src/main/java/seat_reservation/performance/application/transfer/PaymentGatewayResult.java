package seat_reservation.performance.application.transfer;

public record PaymentGatewayResult(
		PaymentOutcome outcome,
		String paymentKey,
		Long approvedAmount,
		String failureCode
) {

	public static PaymentGatewayResult succeeded(String paymentKey, Long approvedAmount) {
		return new PaymentGatewayResult(
				PaymentOutcome.SUCCEEDED,
				paymentKey,
				approvedAmount,
				null
		);
	}

	public static PaymentGatewayResult failed(String failureCode) {
		return new PaymentGatewayResult(
				PaymentOutcome.FAILED,
				null,
				null,
				failureCode
		);
	}

	public static PaymentGatewayResult unknown() {
		return new PaymentGatewayResult(
				PaymentOutcome.UNKNOWN,
				null,
				null,
				null
		);
	}

}
