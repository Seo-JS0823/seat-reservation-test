package seat_reservation.performance.application.usecase;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.global.exception.DataAccessExceptionHelper;
import seat_reservation.performance.application.logger.LoggerMessages;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.PaymentOutcome;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.infrastructure.client.PaymentResults.PaymentStartResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentUsecase {
	
	private final PaymentService payService;
	
	private final PaymentGateway pg;
	
	private final Clock clock;
	
	// 결제 시도
	public CompletableFuture<PaymentResponse> start(UUID holdId, UUID userId) {
		LocalDateTime now = LocalDateTime.now(clock);
		UUID paymentAttemptId = UUID.randomUUID();
				
		// TX1: 결제 시도
		// 실패하면 결제 시도 자체가 시작되지 않은 것이므로 예외로 응답해도 안전
		PaymentStartResult started;
		try {	
			started = payService.startPayment(paymentAttemptId, holdId, userId, now);
		}
		
		catch (OptimisticLockingFailureException e) {
			log.debug(
					"[PaymentUsecase]: startTX1: type={} holdId={} userId={}",
					LoggerMessages.OPTIMISTIC_LOCK, holdId, userId
			);
			
			throw new PaymentException(PaymentError.INVALID_PAYMENT_START, e);
		}
		
		catch (DataIntegrityViolationException e) {
			if (DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_PAYMENT_ATTEMPT)) {
				log.debug(
						"[PaymentUsecase]: startTX1: type={} holdId={} userId={}",
						LoggerMessages.UNIQUE, holdId, userId
				);
				
				throw new PaymentException(PaymentError.INVALID_PAYMENT_START, e);
			}
			
			throw e;
		}

		// PG 호출
		return pg.confirm(started.toConfirmCommand())
				.thenApply(result -> completePayment(paymentAttemptId, result));
	}
	
	/**
	 * PG 호출을 가상 스레드로 호출하고 결과를 받았을 때 completePayment 실행.
	 */
	private PaymentResponse completePayment(UUID paymentAttemptId, PaymentGatewayResult result) {
		try {
			return payService.completePayment(paymentAttemptId, result);
		}
		
		catch (RuntimeException e) {
			if (result.outcome() == PaymentOutcome.SUCCEEDED) {
				log.error(
						"[PaymentUsecase]: startTX2: 승인 후 확정 실패 paymentAttemptId={} paymentKey={}",
						paymentAttemptId, result.paymentKey(), e
				);
			} else {
				log.error(
						"[PaymentUsecase]: startTX2: 결과 반영 실패 paymentAttemptId={} outcome={}",
						paymentAttemptId, result.outcome(), e
				);
			}
			
			return PaymentResponse.processing(paymentAttemptId);
		}
	}
	
}
