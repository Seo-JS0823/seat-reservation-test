package seat_reservation.performance.application.usecase;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.performance.application.logger.LoggerMessages;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.infrastructure.client.PaymentResults.PaymentStartResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentUsecase {
	
	private final PaymentService payService;
	
	private final PaymentGateway pg;
	
	private final Clock clock;
	
	// 결제 시도
	public void start(UUID holdId, UUID userId) {
		try {
			LocalDateTime now = LocalDateTime.now(clock);
			UUID paymentAttemptId = UUID.randomUUID();
			
			// TX1: 결제 시도
			PaymentStartResult paymentStart = payService.startPayment(paymentAttemptId, holdId, userId, now);
			
			// 외부 PG API 호출
			PaymentGatewayResult paymentGatewayResult = pg.confirm(paymentStart.toConfirmCommand());
			
			
			
		} catch (OptimisticLockingFailureException e) {
			log.debug(
					"[PaymentUsecase]: start: type={} holdId={} userId={}",
					LoggerMessages.OPTIMISTIC_LOCK, holdId, userId
			);
			
			throw new PaymentException(PaymentError.INVALID_PAYMENT_START);
		}
	}
}
