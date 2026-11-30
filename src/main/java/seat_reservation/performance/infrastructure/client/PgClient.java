package seat_reservation.performance.infrastructure.client;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentResults.PaymentResult;

@Component
@RequiredArgsConstructor
public class PgClient implements PaymentGateway {
	
	@Override
	public PaymentResult confirm(PaymentConfirmCommand command) {
		// TODO Auto-generated method stub
		return null;
	}

}
