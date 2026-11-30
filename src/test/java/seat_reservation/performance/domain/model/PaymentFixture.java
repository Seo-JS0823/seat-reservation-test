package seat_reservation.performance.domain.model;

import java.time.Duration;
import java.util.UUID;

import org.springframework.test.util.ReflectionTestUtils;

import seat_reservation.config.TestClock;

/**
 * 결제 시작 직후 상태의 seat / hold / attempt 묶음
 */
public record PaymentFixture(
		SessionSeat seat,
		SeatHold hold,
		PaymentAttempt attempt
) {

	static final long PRICE = 10_000L;
	
	static PaymentFixture paymentPending() {
		// 1. 좌석 생성
		SessionSeat seat = new SessionSeat();
		ReflectionTestUtils.setField(seat, "status", SeatStatus.AVAILABLE);
		ReflectionTestUtils.setField(seat, "price", PRICE);
		
		// 2. 점유 생성
		UUID holdId = UUID.randomUUID();
		seat.availableOnlySeatHold(holdId);
		SeatHold hold = SeatHold.hold(holdId, seat, UUID.randomUUID(), TestClock.NOW, Duration.ofMinutes(5));
		
		// 3. 결제 시작 생성
		hold.startPayment(TestClock.NOW);
		PaymentAttempt attempt = PaymentAttempt.start(UUID.randomUUID(), hold, PRICE, TestClock.NOW);
		
		return new PaymentFixture(seat, hold, attempt);
	}
}
