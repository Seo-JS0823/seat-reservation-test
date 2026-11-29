package seat_reservation.performance.application.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.transfer.PaymentResults.PaymentStartResult;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;
import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.model.SeatHold;
import seat_reservation.performance.domain.repository.PaymentRepository;
import seat_reservation.performance.domain.repository.SeatRepository;

@Service
@RequiredArgsConstructor
public class PaymentService {

	private final SeatRepository seatRepo;
	
	private final PaymentRepository payRepo;
	
	private final Clock clock;
	
	@Transactional
	public PaymentStartResult startPayment(UUID paymentAttemptId, UUID holdId, UUID userId, LocalDateTime now) {
		// 점유 내역 조회 + SessionSeat JOIN FETCH
		SeatHold hold = seatRepo.findMeHoldingSeat(holdId, userId)
				.orElseThrow(() -> new SeatException(SeatError.SEAT_HOLDING_NOT_FOUND));

		// 결제 가능 여부 검사
		hold.validatePaymentAttempt(now);
		
		// 결제 가능 여부 검사 통과 후 좌석과 점유를 결제 예약 상태로 변경
		hold.startPayment(now);
		
		// 결제 시도 생성
		Long amount = hold.getSeat().getPrice();
		
		PaymentAttempt paymentAttempt = PaymentAttempt.start(paymentAttemptId, hold, amount, now);
		
		payRepo.save(paymentAttempt);
		
		return PaymentStartResult.start(paymentAttempt, hold);
	}
}
