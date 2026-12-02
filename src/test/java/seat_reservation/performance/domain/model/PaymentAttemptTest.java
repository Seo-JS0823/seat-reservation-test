package seat_reservation.performance.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import seat_reservation.config.TestClock;
import seat_reservation.performance.domain.exception.PaymentException;

public class PaymentAttemptTest {

	@Test
	@DisplayName("Fixture: 결제 시작 직후 상태")
	void fixture_isPaymentPending() {
		PaymentFixture f = PaymentFixture.paymentPending();
		
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.PENDING);
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_PENDING);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.PAYMENT_PENDING);
		assertThat(f.seat().getCurrentHoldId()).isEqualTo(f.hold().getHoldId());
	}
	
	@Test
	@DisplayName("Success: attempt SUCCEEDED / hold COMPLETED / seat RESERVED")
	void success_fromPending() {
		PaymentFixture f = PaymentFixture.paymentPending();
		UUID reservationId = UUID.randomUUID();
		LocalDateTime resolvedAt = TestClock.NOW.plusSeconds(3);
		
		f.attempt().success("pk-1", PaymentFixture.PRICE, reservationId, resolvedAt);
		
		// attempt
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
		assertThat(f.attempt().getExternalReference()).isEqualTo("pk-1");
		assertThat(f.attempt().getResolvedAt()).isEqualTo(resolvedAt);
		
		// hold
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.COMPLETED);
		assertThat(f.hold().getEndedAt()).isEqualTo(resolvedAt);
		
		// seat
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.RESERVED);
		assertThat(f.seat().getCurrentReservationId()).isEqualTo(reservationId);
	}
	
	@Test
	@DisplayName("Failed: attempt FAILED / hold PAYMENT_FAILED / seat AVAILABLE")
	void failed_fromPending() {
		PaymentFixture f = PaymentFixture.paymentPending();
		LocalDateTime resolvedAt = TestClock.NOW.plusSeconds(3);
		
		f.attempt().failed("DECLINED", resolvedAt);
		
		// attempt
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.FAILED);
		assertThat(f.attempt().getFailureReason()).isEqualTo("DECLINED");
		assertThat(f.attempt().getResolvedAt()).isEqualTo(resolvedAt);
		
		// hold
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_FAILED);
		assertThat(f.hold().getEndedAt()).isEqualTo(resolvedAt);
		
		// seat
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
		assertThat(f.seat().getCurrentHoldId()).isNull();
	}
	
	@Test
	@DisplayName("Success: 두 번째 요청은 무시되고 첫 결과를 유지한다.")
	void success_idempotency() {
		PaymentFixture f = PaymentFixture.paymentPending();
		UUID firstReservationId = UUID.randomUUID();
		LocalDateTime firstAt = TestClock.NOW.plusSeconds(3);
		
		f.attempt().success("pk-1", PaymentFixture.PRICE, firstReservationId, firstAt);
		f.attempt().success("pk-2", PaymentFixture.PRICE, firstReservationId, firstAt);
		
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
		assertThat(f.attempt().getExternalReference()).isEqualTo("pk-1");
		assertThat(f.attempt().getResolvedAt()).isEqualTo(firstAt);
		assertThat(f.seat().getCurrentReservationId()).isEqualTo(firstReservationId);
	}
	
	@Test
	@DisplayName("Failed: 두 번째 요청은 무시되고 첫 사유를 유지한다.")
	void failed_idempotency() {
		PaymentFixture f = PaymentFixture.paymentPending();
		LocalDateTime firstAt = TestClock.NOW.plusSeconds(3);
		
		f.attempt().failed("DECLINED", firstAt);
		f.attempt().failed("TIMEOUT", firstAt.plusSeconds(10));
		
		assertThat(f.attempt().getFailureReason()).isEqualTo("DECLINED");
		assertThat(f.attempt().getResolvedAt()).isEqualTo(firstAt);
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_FAILED);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
	}
	
	@Test
	@DisplayName("Contradiction: SUCCEEDED 후 FAILED → 예외, 좌석은 RESERVED 유지")
	void failed_afterSuccess_throws() {
		PaymentFixture f = PaymentFixture.paymentPending();
		UUID reservationId = UUID.randomUUID();
		f.attempt().success("pk-1", PaymentFixture.PRICE, reservationId, TestClock.NOW.plusSeconds(3));
		
		assertThatThrownBy(() -> f.attempt().failed("DECLINED", TestClock.NOW.plusSeconds(10)))
				.isInstanceOf(PaymentException.class);
		
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
		assertThat(f.attempt().getFailureReason()).isNull();
		assertThat(f.attempt().getExternalReference()).isEqualTo("pk-1");
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.COMPLETED);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.RESERVED);
		assertThat(f.seat().getCurrentReservationId()).isEqualTo(reservationId);
	}
	
	@Test
	@DisplayName("Contradiction: FAILED 후 SUCCEEDED → 예외, 좌석은 AVAILABLE 유지")
	void success_afterFaild_throws() {
		PaymentFixture f = PaymentFixture.paymentPending();
		f.attempt().failed("DECLINED", TestClock.NOW.plusSeconds(3));

		assertThatThrownBy(() -> f.attempt().success("pk-1", PaymentFixture.PRICE, UUID.randomUUID(), TestClock.NOW.plusSeconds(10)))
				.isInstanceOf(PaymentException.class);

		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.FAILED);
		assertThat(f.attempt().getExternalReference()).isNull();
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
		assertThat(f.seat().getCurrentReservationId()).isNull();
	}
	
	@Test
	@DisplayName("markUnknown: PENDING일 때만 UNKNOWN, 확정된 결과는 건드리지 않음")
	void markUnknown_onlyFromPending() {
		// PENDING → UNKNOWN, 좌석은 그대로 잡혀 있어야 함
		PaymentFixture pending = PaymentFixture.paymentPending();
		pending.attempt().markUnknown();
		
		assertThat(pending.attempt().getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
		assertThat(pending.attempt().getResolvedAt()).isNull();
		assertThat(pending.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_PENDING);
		assertThat(pending.seat().getStatus()).isEqualTo(SeatStatus.PAYMENT_PENDING);

		// SUCCEEDED → markUnknown 무시
		PaymentFixture succeeded = PaymentFixture.paymentPending();
		succeeded.attempt().success("pk-1", PaymentFixture.PRICE, UUID.randomUUID(), TestClock.NOW.plusSeconds(3));
		succeeded.attempt().markUnknown();
		
		assertThat(succeeded.attempt().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
	}
	
	@Test
	@DisplayName("markUnknown: UNKNOWN 상태 후 뒤늦게 SUCCEEDED 도착 → 정상 확정")
	void unknown_thenSuccess() {
		PaymentFixture f = PaymentFixture.paymentPending();
		f.attempt().markUnknown();
		
		f.attempt().success("pk-1", PaymentFixture.PRICE, UUID.randomUUID(), TestClock.NOW.plusSeconds(30));
		
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.COMPLETED);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.RESERVED);
	}
	
	@Test
	@DisplayName("markUnknown: UNKNOWN 상태 후 뒤늦게 FAILED 도착 → 좌석 반환")
	void unknown_thenFailed() {
		PaymentFixture f = PaymentFixture.paymentPending();
		f.attempt().markUnknown();

		f.attempt().failed("DECLINED", TestClock.NOW.plusSeconds(30));

		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.FAILED);
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_FAILED);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
	}
	
	@Test
	@DisplayName("금액 불일치: MANUAL_REVIEW, paymentKey와 사유 기록, 좌석/점유는 그대로")
	void success_amountMismatch_holdsForReview() {
		PaymentFixture f = PaymentFixture.paymentPending();

		f.attempt().success("pk-1", PaymentFixture.PRICE + 1, UUID.randomUUID(), TestClock.NOW.plusSeconds(3));

		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.MANUAL_REVIEW);
		assertThat(f.attempt().getExternalReference()).isEqualTo("pk-1");
		assertThat(f.attempt().getFailureReason()).isEqualTo("AMOUNT_MISMATCH");
		assertThat(f.attempt().getResolvedAt()).isNull();
		assertThat(f.hold().getStatus()).isEqualTo(HoldStatus.PAYMENT_PENDING);
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.PAYMENT_PENDING);
	}

	@Test
	@DisplayName("금액 불일치: 같은 응답이 다시 와도 예외 없이 MANUAL_REVIEW 유지")
	void success_amountMismatch_idempotent() {
		PaymentFixture f = PaymentFixture.paymentPending();

		f.attempt().success("pk-1", PaymentFixture.PRICE + 1, UUID.randomUUID(), TestClock.NOW.plusSeconds(3));
		f.attempt().success("pk-1", PaymentFixture.PRICE + 1, UUID.randomUUID(), TestClock.NOW.plusSeconds(10));

		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.MANUAL_REVIEW);
	}

	@Test
	@DisplayName("금액 불일치: 이미 FAILED면 모순 → 예외")
	void success_amountMismatch_afterFailed_throws() {
		PaymentFixture f = PaymentFixture.paymentPending();
		f.attempt().failed("DECLINED", TestClock.NOW.plusSeconds(3));

		assertThatThrownBy(() -> f.attempt().success("pk-1", PaymentFixture.PRICE + 1, UUID.randomUUID(), TestClock.NOW.plusSeconds(10)))
				.isInstanceOf(PaymentException.class);
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.FAILED);
	}

	@Test
	@DisplayName("escalate: PENDING은 기한이 지나도 올리지 않음 (UNKNOWN 전용)")
	void escalate_pending_ignored() {
		PaymentFixture f = PaymentFixture.paymentPending();

		boolean escalated = f.attempt().escalateIfOverdue(TestClock.NOW.plusMinutes(1));

		assertThat(escalated).isFalse();
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.PENDING);
	}

	@Test
	@DisplayName("escalate: 기한 지난 UNKNOWN → MANUAL_REVIEW, 사유 RECOVERY_TIMEOUT")
	void escalate_unknown_overdue() {
		PaymentFixture f = PaymentFixture.paymentPending();
		f.attempt().markUnknown();

		boolean escalated = f.attempt().escalateIfOverdue(TestClock.NOW.plusMinutes(1));

		assertThat(escalated).isTrue();
		assertThat(f.attempt().getStatus()).isEqualTo(PaymentStatus.MANUAL_REVIEW);
		assertThat(f.attempt().getFailureReason()).isEqualTo("RECOVERY_TIMEOUT");
		assertThat(f.seat().getStatus()).isEqualTo(SeatStatus.PAYMENT_PENDING);
	}
}
