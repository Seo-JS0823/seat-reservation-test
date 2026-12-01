package seat_reservation.performance.application.port;

import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;

public interface PaymentGateway {

	PaymentGatewayResult confirm(PaymentConfirmCommand command);
	
	PaymentGatewayResult inquire(String orderId);
}
