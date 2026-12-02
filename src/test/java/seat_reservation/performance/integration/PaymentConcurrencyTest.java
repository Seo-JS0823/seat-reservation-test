package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.PaymentResponseStatus;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.infrastructure.client.PaymentResults.PaymentStartResult;
import seat_reservation.support.Outcome;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.StartLine;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class PaymentConcurrencyTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private SessionSeatService seatService;
	
	@Autowired
	private PaymentService paymentService;
	
	private final UUID userId = UUID.randomUUID();
	private final UUID holdId = UUID.randomUUID();
	private long seatId;
	
	@BeforeEach
	void setUp() {
		seatId = testData.createAvailableSeat();
		
		seatService.seatHold(seatId, userId, holdId, TestClock.NOW);
	}
	
	@AfterEach
	void teatDown() {
		testData.deleteSeat(seatId);
	}
	
	@RepeatedTest(20)
	@DisplayName("[동시] 같은 성공 결과 2번: 둘 다 예외 없이 끝나고 한 번만 반영")
	void complete_same_twice() throws Exception {
		UUID attemptId = startedAttempt();
		Outcome<PaymentResponse> first;
		Outcome<PaymentResponse> second;

		try (StartLine line = new StartLine()) {
			Future<PaymentResponse> a = line.submit(() ->
					paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 10_000L)));
			Future<PaymentResponse> b = line.submit(() ->
					paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 10_000L)));
			line.go();
			first = Outcome.of(a);
			second = Outcome.of(b);
		}

		System.out.printf("[same] first=%s, second=%s%n", first.label(), second.label());

		// 늦게 온 쪽도 예외가 아니라 "이미 성공" 응답을 받아야 함
		assertThat(first.succeeded()).isTrue();
		assertThat(second.succeeded()).isTrue();
		assertThat(first.value().status()).isEqualTo(PaymentResponseStatus.SUCCEEDED);
		assertThat(second.value().status()).isEqualTo(PaymentResponseStatus.SUCCEEDED);

		assertThat(testData.findPayment(attemptId).status()).isEqualTo("SUCCEEDED");
		assertThat(testData.findHold(holdId).status()).isEqualTo("COMPLETED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
		assertThat(testData.findReservations(seatId)).hasSize(1);
	}

	@RepeatedTest(20)
	@DisplayName("[동시] 성공 vs 실패: 하나만 이기고, 이긴 결과와 좌석 상태가 일치")
	void complete_success_vs_failed() throws Exception {
		UUID attemptId = startedAttempt();
		Outcome<PaymentResponse> ok;
		Outcome<PaymentResponse> fail;

		try (StartLine line = new StartLine()) {
			Future<PaymentResponse> a = line.submit(() ->
					paymentService.completePayment(attemptId, PaymentGatewayResult.succeeded("pk-1", 10_000L)));
			Future<PaymentResponse> b = line.submit(() ->
					paymentService.completePayment(attemptId, PaymentGatewayResult.failed("CARD_LIMIT")));
			line.go();
			ok = Outcome.of(a);
			fail = Outcome.of(b);
		}

		System.out.printf("[contradict] success=%s, failed=%s%n", ok.label(), fail.label());

		assertThat(ok.succeeded() ^ fail.succeeded()).as("정확히 하나만 반영").isTrue();

		String payStatus = testData.findPayment(attemptId).status();
		String seatStatus = testData.findSeat(seatId).status();

		if (ok.succeeded()) {
			assertThat(fail.error()).isInstanceOf(PaymentException.class);
			assertThat(payStatus).isEqualTo("SUCCEEDED");
			assertThat(seatStatus).isEqualTo("RESERVED");
		} else {
			assertThat(ok.error()).isInstanceOf(PaymentException.class);
			assertThat(payStatus).isEqualTo("FAILED");
			assertThat(seatStatus).isEqualTo("AVAILABLE");
		}
	}
	
	@RepeatedTest(20)
	@DisplayName("[동시] 결제 시작 2번: 하나만 성공, attempt는 1개")
	void start_twice() throws Exception {
		Outcome<PaymentStartResult> a;
		Outcome<PaymentStartResult> b;

		try (StartLine line = new StartLine()) {
			Future<PaymentStartResult> ta = line.submit(() ->
					paymentService.startPayment(UUID.randomUUID(), holdId, userId, TestClock.NOW));
			Future<PaymentStartResult> tb = line.submit(() ->
					paymentService.startPayment(UUID.randomUUID(), holdId, userId, TestClock.NOW));
			line.go();
			a = Outcome.of(ta);
			b = Outcome.of(tb);
		}

		System.out.printf("[start] a=%s, b=%s%n", a.label(), b.label());

		assertThat(a.succeeded() ^ b.succeeded()).as("정확히 하나만 성공").isTrue();
		assertThat(testData.countPaymentAttempts(holdId)).isOne();
		assertThat(testData.findHold(holdId).status()).isEqualTo("PAYMENT_PENDING");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("PAYMENT_PENDING");
	}
	
	private UUID startedAttempt() {
		UUID attemptId = UUID.randomUUID();
		paymentService.startPayment(attemptId, holdId, userId, TestClock.NOW);
		return attemptId;
	}
}
