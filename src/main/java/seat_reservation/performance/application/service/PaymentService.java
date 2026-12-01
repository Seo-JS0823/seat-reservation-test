package seat_reservation.performance.application.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;
import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.domain.model.SeatHold;
import seat_reservation.performance.domain.repository.PaymentRepository;
import seat_reservation.performance.domain.repository.SeatRepository;
import seat_reservation.performance.infrastructure.client.PaymentResults.PaymentStartResult;

@Service
@RequiredArgsConstructor
public class PaymentService {

	private final SeatRepository seatRepo;
	
	private final PaymentRepository payRepo;
	
	private final Clock clock;
	
	/**
	 * 락 순서
	 * 1. SessionSeat 좌석행
	 * 2. SeatHold 점유행
	 */
	@Transactional
	public PaymentStartResult startPayment(UUID paymentAttemptId, UUID holdId, UUID userId, LocalDateTime now) {
		// 점유 내역 조회 + SessionSeat JOIN FETCH
		SeatHold hold = seatRepo.findMeHoldingSeat(holdId, userId)
				.orElseThrow(() -> new SeatException(SeatError.SEAT_HOLDING_NOT_FOUND));
		
		// 결제 가능 여부 검사와 함께 좌석과 점유를 결제 예약 상태로 변경
		hold.startPayment(now);
		
		// 결제 시도 생성
		Long amount = hold.getSeat().getPrice();
		
		PaymentAttempt paymentAttempt = PaymentAttempt.start(paymentAttemptId, hold, amount, now);
		
		payRepo.save(paymentAttempt);
		
		return PaymentStartResult.start(paymentAttempt, hold);
	}
	
	@Transactional
	public PaymentResponse completePayment(UUID paymentAttemptId, PaymentGatewayResult paymentGatewayResult) {
		Long seatId = payRepo.findSeatIdById(paymentAttemptId)
				.orElseThrow(() -> new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
		
		// 비관적 락
		// 좌석 잠금 후 조회
		seatRepo.findByIdForUpdate(seatId)
				.orElseThrow(() -> new SeatException(SeatError.SESSION_SEAT_NOT_FOUND));
		
		// 좌석 잠금 획득 후 결제 시도 조회
		PaymentAttempt attempt = payRepo.findByIdWithHold(paymentAttemptId)
				.orElseThrow(() -> new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
		
		LocalDateTime now = LocalDateTime.now(clock);
		
		switch (paymentGatewayResult.outcome()) {
			case SUCCEEDED -> {
				// 결제 성공 처리 + 점유 예약 전환 처리 + 좌석 예약 확정 처리
				UUID reservationId = UUID.randomUUID(); // TODO: 임시
				
				attempt.success(paymentGatewayResult.paymentKey(), reservationId, now);
			}
			
			case FAILED -> {
				attempt.failed(paymentGatewayResult.failureCode(), now);
			}
			
			case UNKNOWN -> {
				attempt.markUnknown();
			}
		}
		
		return PaymentResponse.of(attempt);
	}
	
	@Transactional(readOnly = true)
	public List<UUID> findRecoveryTargetIds(LocalDateTime threshold, int batchSize) {
		return payRepo.findRecoveryTargetIds(threshold, batchSize);
	}
	
}
