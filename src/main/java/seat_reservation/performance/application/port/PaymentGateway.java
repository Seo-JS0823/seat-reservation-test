package seat_reservation.performance.application.port;

import java.util.concurrent.CompletableFuture;

import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;

public interface PaymentGateway {

	CompletableFuture<PaymentGatewayResult> confirm(PaymentConfirmCommand command);
	
	CompletableFuture<PaymentGatewayResult> inquire(String orderId);
}
