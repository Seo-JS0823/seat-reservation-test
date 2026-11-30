package seat_reservation.performance.application.port;

import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentResults.PaymentResult;

public interface PaymentGateway {

	PaymentResult confirm(PaymentConfirmCommand command);
}
