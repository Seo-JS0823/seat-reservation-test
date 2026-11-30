package seat_reservation.performance.application.transfer;

public record PaymentGatewayResult(
		PaymentOutcome outcome,
		String paymentKey,
		String failureCode
) {

	public static PaymentGatewayResult succeeded(String paymentKey2) {
		// TODO Auto-generated method stub
		return null;
	}

	public static PaymentGatewayResult failed(String failureCode2) {
		// TODO Auto-generated method stub
		return null;
	}

	public static PaymentGatewayResult unknown() {
		// TODO Auto-generated method stub
		return null;
	}

}
