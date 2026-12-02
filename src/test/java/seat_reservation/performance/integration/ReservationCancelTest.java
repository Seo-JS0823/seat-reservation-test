package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.properties.ReservationProperties;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.ReservationService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.ReservationCancelResponse;
import seat_reservation.performance.domain.exception.ReservationError;
import seat_reservation.performance.domain.exception.ReservationException;
import seat_reservation.performance.domain.model.ReservationStatus;
import seat_reservation.support.Outcome;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.SeatTestData.SeatRow;
import seat_reservation.support.StartLine;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class ReservationCancelTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private SessionSeatService seatService;
	
	@Autowired
	private PaymentService paymentService;
	
	@Autowired
	private ReservationService reservationService;
	
	@Autowired
	private ReservationProperties reservationProperties;
	
	private final UUID userId = UUID.randomUUID();
	private long seatId;
	
	@AfterEach
	void tearDown() {
		testData.deleteSeat(seatId);
	}
	
	@Test
	@DisplayName("취소 성공: 예약 CANCELLED, 좌석 AVAILABLE (점유/예약 참조 없음), 다른 사용자가 바로 점유 가능")
	void cancel_releasesSeat() {
		UUID reservationId = reservedSeat(TestClock.NOW.plusDays(30));
		
		ReservationCancelResponse res = reservationService.cancel(reservationId, userId);
		
		assertThat(res.status()).isEqualTo(ReservationStatus.CANCELLED);
		assertThat(res.cancelledAt()).isEqualTo(TestClock.NOW);
		assertThat(testData.findReservationState(reservationId).status()).isEqualTo("CANCELLED");
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo("AVAILABLE");
		assertThat(seat.currentHoldId()).isNull();
		assertThat(testData.findCurrentReservationId(seatId)).isNull();
		
		// FR-33: 취소된 좌석은 다시 점유할 수 있다
		seatService.seatHold(seatId, UUID.randomUUID(), UUID.randomUUID(), TestClock.NOW);
		assertThat(testData.findSeat(seatId).status()).isEqualTo("HELD");
	}
	
	@Test
	@DisplayName("이미 취소된 예약을 다시 취소: 예외 없이 CANCELLED (멱등)")
	void cancel_twice_idempotent() {
		UUID reservationId = reservedSeat(TestClock.NOW.plusDays(30));
		reservationService.cancel(reservationId, userId);
		
		ReservationCancelResponse again = reservationService.cancel(reservationId, userId);
		
		assertThat(again.status()).isEqualTo(ReservationStatus.CANCELLED);
		assertThat(again.cancelledAt()).isEqualTo(TestClock.NOW);
		assertThat(testData.findSeat(seatId).status()).isEqualTo("AVAILABLE");
	}
	
	@Test
	@DisplayName("남의 예약과 없는 예약은 똑같이 RESERVATION_NOT_FOUND, 예약은 그대로")
	void cancel_otherUserOrMissing_notFound() {
		UUID reservationId = reservedSeat(TestClock.NOW.plusDays(30));
		
		assertThatThrownBy(() -> reservationService.cancel(reservationId, UUID.randomUUID()))
				.isInstanceOf(ReservationException.class)
				.extracting("error").isEqualTo(ReservationError.RESERVATION_NOT_FOUND);
		
		assertThatThrownBy(() -> reservationService.cancel(UUID.randomUUID(), userId))
				.isInstanceOf(ReservationException.class)
				.extracting("error").isEqualTo(ReservationError.RESERVATION_NOT_FOUND);
		
		assertThat(testData.findReservationState(reservationId).status()).isEqualTo("CONFIRMED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
	}
	
	@Test
	@DisplayName("취소 마감 시각 정각(공연 시작 - 제한시간)이면 취소 불가, 예약과 좌석은 그대로")
	void cancel_atDeadline_rejected() {
		LocalDateTime startAt = TestClock.NOW.plus(reservationProperties.cancelDeadline());
		UUID reservationId = reservedSeat(startAt);
		
		assertThatThrownBy(() -> reservationService.cancel(reservationId, userId))
				.isInstanceOf(ReservationException.class)
				.extracting("error").isEqualTo(ReservationError.RESERVATION_CANCEL_DEADLINE_PASSED);
		
		assertThat(testData.findReservationState(reservationId).status()).isEqualTo("CONFIRMED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
	}
	
	@Test
	@DisplayName("마감 1초 전이면 취소 가능")
	void cancel_oneSecondBeforeDeadline_allowed() {
		LocalDateTime startAt = TestClock.NOW.plus(reservationProperties.cancelDeadline()).plusSeconds(1);
		UUID reservationId = reservedSeat(startAt);
		
		assertThat(reservationService.cancel(reservationId, userId).status())
				.isEqualTo(ReservationStatus.CANCELLED);
	}
	
	@RepeatedTest(10)
	@DisplayName("[동시] 같은 예약 취소 2번: 둘 다 CANCELLED, 좌석은 한 번만 AVAILABLE로")
	void cancel_concurrently_twice() throws Exception {
		UUID reservationId = reservedSeat(TestClock.NOW.plusDays(30));
		Outcome<ReservationCancelResponse> first;
		Outcome<ReservationCancelResponse> second;
		
		try (StartLine line = new StartLine()) {
			Future<ReservationCancelResponse> a = line.submit(() -> reservationService.cancel(reservationId, userId));
			Future<ReservationCancelResponse> b = line.submit(() -> reservationService.cancel(reservationId, userId));
			line.go();
			first = Outcome.of(a);
			second = Outcome.of(b);
		}
		
		assertThat(first.succeeded()).isTrue();
		assertThat(second.succeeded()).isTrue();
		assertThat(first.value().status()).isEqualTo(ReservationStatus.CANCELLED);
		assertThat(second.value().status()).isEqualTo(ReservationStatus.CANCELLED);
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo("AVAILABLE");
		assertThat(seat.currentHoldId()).isNull();
	}
	
	// 실제 흐름(점유 → 결제 시작 → 결제 성공)으로 예약을 만들고 예약 ID를 돌려준다
	private UUID reservedSeat(LocalDateTime sessionStartAt) {
		seatId = testData.createAvailableSeat(sessionStartAt);
		
		UUID holdId = UUID.randomUUID();
		UUID attemptId = UUID.randomUUID();
		
		seatService.seatHold(seatId, userId, holdId, TestClock.NOW);
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-" + attemptId, 10_000L));
		
		return testData.findCurrentReservationId(seatId);
	}
}