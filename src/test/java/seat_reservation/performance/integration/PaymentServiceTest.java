package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.PaymentResponseStatus;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.SeatTestData.PaymentRow;
import seat_reservation.support.SeatTestData.ReservationRow;
import seat_reservation.support.SeatTestData.SeatRow;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class PaymentServiceTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	SessionSeatService seatService;
	
	@Autowired
	PaymentService paymentService;
	
	private final UUID userId = UUID.randomUUID();
	private final UUID holdId = UUID.randomUUID();
	private final UUID attemptId = UUID.randomUUID();
	private long seatId;
	
	@BeforeEach
	void setUp() {
		// 가격 10_000
		seatId = testData.createAvailableSeat();
		
		// 만료 전 ACTIVE 점유
		seatService.seatHold(seatId, userId, holdId, TestClock.NOW);
	}
	
	@AfterEach
	void tearDown() {
		testData.deleteSeat(seatId);
	}
	
	@Test
	@DisplayName("startPayment: attempt PENDING 저장, hold/seat PAYMENT_PENDING")
	void start_savePendingAttempt() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("PENDING");
		assertThat(pay.amount()).isEqualTo(10_000L);
		assertThat(pay.resolvedAt()).isNull();
		
		assertThat(testData.findHold(holdId).status()).isEqualTo("PAYMENT_PENDING");
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo("PAYMENT_PENDING");
		assertThat(seat.currentHoldId()).isEqualTo(holdId);
	}
	
	@Test
	@DisplayName("completePayment(SUCCEEDED): seat RESERVED")
	void complete_succeeded() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		
		PaymentResponse res = paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 10_000L));
		
		assertThat(res.status()).isEqualTo(PaymentResponseStatus.SUCCEEDED);
		
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("SUCCEEDED");
		assertThat(pay.externalReference()).isEqualTo("pk-1");
		assertThat(pay.resolvedAt()).isEqualTo(TestClock.NOW);
		
		assertThat(testData.findHold(holdId).status()).isEqualTo("COMPLETED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
		
		// assertThat(testData.findCurrentReservationId(seatId)).isNotNull();
		
		// 예약: 1건, 예약자 = 점유한 식별자, 확정 당시 좌석 정보 스냅샷
		List<ReservationRow> reservations = testData.findReservations(seatId);
		assertThat(reservations).hasSize(1);
		
		ReservationRow r = reservations.get(0);
		assertThat(r.reservationId()).isEqualTo(testData.findCurrentReservationId(seatId));
		assertThat(r.userId()).isEqualTo(userId);
		assertThat(r.paymentAttemptId()).isEqualTo(attemptId);
		assertThat(r.seatNumber()).isEqualTo(1);
		assertThat(r.grade()).isEqualTo("VIP");
		assertThat(r.price()).isEqualTo(10_000L);
		assertThat(r.status()).isEqualTo("CONFIRMED");
		assertThat(r.confirmedAt()).isEqualTo(TestClock.NOW);
	}
	
	@Test
	@DisplayName("completePayment(SUCCEEDED, 금액 불일치): MANUAL_REVIEW, 좌석 PAYMENT_PENDING 유지, 응답 PROCESSING")
	void complete_amountMismatch() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		
		PaymentResponse res = paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 9_000L));
		
		assertThat(res.status()).isEqualTo(PaymentResponseStatus.PROCESSING);
		
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("MANUAL_REVIEW");
		assertThat(pay.failureReason()).isEqualTo("AMOUNT_MISMATCH");
		assertThat(pay.externalReference()).isEqualTo("pk-1");
		assertThat(pay.resolvedAt()).isNull();
		
		assertThat(testData.findHold(holdId).status()).isEqualTo("PAYMENT_PENDING");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("PAYMENT_PENDING");
		assertThat(testData.findReservations(seatId)).isEmpty();
	}
	
	@Test
	@DisplayName("completePayment(FAILED): seat AVAILABLE, 살아 있는 점유 없음")
	void complete_failed() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		
		PaymentResponse res = paymentService.completePayment(attemptId, PaymentGatewayResult.failed("CARD_LIMIT"));
		
		assertThat(res.status()).isEqualTo(PaymentResponseStatus.FAILED);
		assertThat(res.failureCode()).isEqualTo("CARD_LIMIT");
		
		assertThat(testData.findPayment(attemptId).status()).isEqualTo("FAILED");
		assertThat(testData.findHold(holdId).status()).isEqualTo("PAYMENT_FAILED");
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo("AVAILABLE");
		assertThat(seat.currentHoldId()).isNull();
		assertThat(testData.countLiveHolds(seatId)).isZero();
	}
	
	@Test
	@DisplayName("completePayment(UNKNOWN): 좌석은 계속 잡혀 있고 응답은 PROCESSING")
	void complete_unknown() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		
		PaymentResponse res = paymentService.completePayment(attemptId, PaymentGatewayResult.unknown());
		
		assertThat(res.status()).isEqualTo(PaymentResponseStatus.PROCESSING);
		
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("UNKNOWN");
		assertThat(pay.resolvedAt()).isNull();
		
		assertThat(testData.findHold(holdId).status()).isEqualTo("PAYMENT_PENDING");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("PAYMENT_PENDING");
	}
	
	@Test
	@DisplayName("getPayment: 본인 결제는 현재 상태 조회 (UNKNOWN → PROCESSING, 확정 후 SUCCEEDED)")
	void get_owner() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		paymentService.completePayment(attemptId, PaymentGatewayResult.unknown());

		assertThat(paymentService.getPayment(attemptId, userId).status())
				.isEqualTo(PaymentResponseStatus.PROCESSING);

		paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 10_000L));

		assertThat(paymentService.getPayment(attemptId, userId).status())
				.isEqualTo(PaymentResponseStatus.SUCCEEDED);
	}

	@Test
	@DisplayName("getPayment: 남의 결제와 없는 결제는 똑같이 PAYMENT_ATTEMPT_NOT_FOUND")
	void get_otherUserOrMissing_notFound() {
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);

		assertThatThrownBy(() -> paymentService.getPayment(attemptId, UUID.randomUUID()))
				.isInstanceOf(PaymentException.class)
				.extracting("error").isEqualTo(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND);

		assertThatThrownBy(() -> paymentService.getPayment(UUID.randomUUID(), userId))
				.isInstanceOf(PaymentException.class)
				.extracting("error").isEqualTo(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND);
	}
}
