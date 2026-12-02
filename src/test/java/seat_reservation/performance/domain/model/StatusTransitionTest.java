package seat_reservation.performance.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.exception.ReservationException;
import seat_reservation.performance.domain.exception.SeatException;

public class StatusTransitionTest {

	@ParameterizedTest(name = "{0} → {1} : {2}")
	@CsvSource({
		"PENDING,       SUCCEEDED,     true",
		"PENDING,       UNKNOWN,       true",
		"PENDING,       MANUAL_REVIEW, true",   // 조회 한 번은 실패해야 수동 확인
		"UNKNOWN,       SUCCEEDED,     true",    // 늦게 온 성공
		"UNKNOWN,       MANUAL_REVIEW, true",
		"UNKNOWN,       UNKNOWN,       false",   // 같은 상태는 전이가 아님
		"MANUAL_REVIEW, FAILED,        true",
		"MANUAL_REVIEW, UNKNOWN,       false",   // 사람이 보는 건을 자동 복구로 되돌리지 않음
		"SUCCEEDED,     FAILED,        false",   // 모순 결과
		"FAILED,        SUCCEEDED,     false",
	})
	@DisplayName("PaymentStatus 전이 규칙")
	void payment(PaymentStatus from, PaymentStatus to, boolean allowed) {
		assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
	}

	@ParameterizedTest(name = "{0} → {1} : {2}")
	@CsvSource({
		"ACTIVE,          PAYMENT_PENDING, true",
		"ACTIVE,          EXPIRED,         true",
		"ACTIVE,          COMPLETED,       false",   // 결제 없이 완료 불가
		"PAYMENT_PENDING, EXPIRED,         false",   // 결제 중에는 만료되지 않음
		"PAYMENT_PENDING, RELEASED,        false",   // 결제 중에는 사용자 취소 불가
		"PAYMENT_PENDING, PAYMENT_FAILED,  true",
		"EXPIRED,         ACTIVE,          false",
	})
	@DisplayName("HoldStatus 전이 규칙")
	void hold(HoldStatus from, HoldStatus to, boolean allowed) {
		assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
	}

	@ParameterizedTest(name = "{0} → {1} : {2}")
	@CsvSource({
		"AVAILABLE,       HELD,            true",
		"AVAILABLE,       PAYMENT_PENDING, false",   // 점유 없이 결제 불가
		"HELD,            AVAILABLE,       true",
		"PAYMENT_PENDING, AVAILABLE,       true",    // 결제 실패
		"PAYMENT_PENDING, HELD,            false",
		"RESERVED,        AVAILABLE,       true",    // 예약 취소
		"RESERVED,        HELD,            false"    // 예약 좌석을 바로 다른 점유로 넘기지 않음 (이중 판매 방지)
	})
	@DisplayName("SeatStatus 전이 규칙")
	void seat(SeatStatus from, SeatStatus to, boolean allowed) {
		assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
	}
	
	@ParameterizedTest(name = "{0} → {1} : {2}")
	@CsvSource({
		"CONFIRMED, CANCELLED, true",
		"CANCELLED, CONFIRMED, false"
	})
	@DisplayName("ReservationStatus 전이 규칙")
	void reservation(ReservationStatus from, ReservationStatus to, boolean allowed) {
		assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
	}

	@Test
	@DisplayName("허용되지 않은 전이는 각 도메인 예외, null은 항상 불가")
	void transitionTo_throws() {
		assertThatThrownBy(() -> PaymentStatus.SUCCEEDED.transitionTo(PaymentStatus.FAILED))
				.isInstanceOf(PaymentException.class);
		assertThatThrownBy(() -> HoldStatus.EXPIRED.transitionTo(HoldStatus.ACTIVE))
				.isInstanceOf(SeatException.class);
		assertThatThrownBy(() -> SeatStatus.RESERVED.transitionTo(SeatStatus.HELD))
				.isInstanceOf(SeatException.class);
		assertThatThrownBy(() -> ReservationStatus.CANCELLED.transitionTo(ReservationStatus.CONFIRMED))
				.isInstanceOf(ReservationException.class);
		assertThat(PaymentStatus.PENDING.canTransitionTo(null)).isFalse();
	}

	@Test
	@DisplayName("최종 상태")
	void terminal() {
		assertThat(PaymentStatus.SUCCEEDED.isTerminal()).isTrue();
		assertThat(PaymentStatus.MANUAL_REVIEW.isTerminal()).isFalse();
		assertThat(HoldStatus.COMPLETED.isTerminal()).isTrue();
		assertThat(HoldStatus.PAYMENT_PENDING.isTerminal()).isFalse();
		assertThat(ReservationStatus.CANCELLED.isTerminal()).isTrue();
		assertThat(SeatStatus.RESERVED.isTerminal()).isFalse();
	}
}
