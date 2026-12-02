package seat_reservation.performance.application.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;
import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.domain.model.PaymentStatus;
import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.model.SeatHold;
import seat_reservation.performance.domain.model.SessionSeat;
import seat_reservation.performance.domain.repository.PaymentRepository;
import seat_reservation.performance.domain.repository.ReservationRepository;
import seat_reservation.performance.domain.repository.SeatRepository;
import seat_reservation.performance.infrastructure.client.PaymentResults.PaymentStartResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

	private final SeatRepository seatRepo;
	
	private final PaymentRepository payRepo;
	
	private final ReservationRepository reservationRepo;
	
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
		PaymentAttempt attempt = lockAndLoad(paymentAttemptId);
		
		LocalDateTime now = LocalDateTime.now(clock);
		
		switch (paymentGatewayResult.outcome()) {
			case SUCCEEDED -> {
				UUID reservationId = UUID.randomUUID();
				
				boolean confirmed = attempt.success(
						paymentGatewayResult.paymentKey(),
						paymentGatewayResult.approvedAmount(),
						reservationId,
						now
				);
				
				// 호출 시 SUCCEEDED가 된 경우에만 예약 생성
				// 이미 성공 = 예약 있음
				// 금액 불일치 = MANUAL_REVIEW
				if (confirmed) {
					reservationRepo.save(Reservation.confirm(reservationId, attempt, now));
				}
				
				if (attempt.getStatus() == PaymentStatus.MANUAL_REVIEW) {
					log.warn(
							"[PaymentService]: 승인 금액 불일치, 관리자 확인 필요. paymentAttemptId={} requested={} approved={}",
							paymentAttemptId, attempt.getAmount(), paymentGatewayResult.approvedAmount()
					);
				}
			}
			case FAILED -> attempt.failed(paymentGatewayResult.failureCode(), now);
			case UNKNOWN -> attempt.markUnknown();
		}
		
		return PaymentResponse.of(attempt);
	}
	
	/**
	 * 자동 복구 기한이 지난 UNKNOWN 결제를 수동 확인 상태로 올린다.
	 * 늦게 온 결과(completePayment)와 같은 좌석 락을 잡아서 Lost Update 방지
	 */
	@Transactional
	public boolean escalateIfOverdue(UUID paymentAttemptId, LocalDateTime cutoff) {
		PaymentAttempt attempt = lockAndLoad(paymentAttemptId);
		
		return attempt.escalateIfOverdue(cutoff);
	}
	
	/**
	 * 본인 결제만 조회한다.
	 * 남의 결제는 404로 응답
	 */
	@Transactional(readOnly = true)
	public PaymentResponse getPayment(UUID paymentAttemptId, UUID userId) {
		PaymentAttempt attempt = payRepo.findByIdWithHold(paymentAttemptId)
				.filter(found -> found.isOwnerBy(userId))
				.orElseThrow(() -> new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
		
		return PaymentResponse.of(attempt);
	}
	
	@Transactional(readOnly = true)
	public List<UUID> findRecoveryTargetIds(LocalDateTime threshold, int batchSize) {
		return payRepo.findRecoveryTargetIds(threshold, batchSize);
	}
	
	/*
	 * 락 순서
	 * 1. SessionSeat 좌석행 (비관적 락)
	 * 2. PaymentAttempt + SeatHold 조회
	 */
	private PaymentAttempt lockAndLoad(UUID paymentAttemptId) {
		Long seatId = payRepo.findSeatIdById(paymentAttemptId)
				.orElseThrow(() -> new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
		
		seatRepo.findByIdForUpdate(seatId)
				.orElseThrow(() -> new SeatException(SeatError.SESSION_SEAT_NOT_FOUND));
		
		return payRepo.findByIdWithHold(paymentAttemptId)
				.orElseThrow(() -> new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
	}
	
}
