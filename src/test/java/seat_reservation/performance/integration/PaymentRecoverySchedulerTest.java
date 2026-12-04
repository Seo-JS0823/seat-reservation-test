package seat_reservation.performance.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClient;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.properties.PaymentRecoveryProperties;
import seat_reservation.performance.application.properties.PgProperties;
import seat_reservation.performance.application.scheduler.PaymentRecoveryScheduler;
import seat_reservation.performance.application.scheduler.PaymentRecoveryScheduler.RecoveryOutcome;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.infrastructure.client.PgClient;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.SeatTestData.PaymentRow;
import seat_reservation.support.SeatTestData.ReservationRow;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class PaymentRecoverySchedulerTest {

	@RegisterExtension
	static WireMockExtension pg = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.resetOnEachTest(false)
			.build();
	
	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private SessionSeatService seatService;
	
	@Autowired
	private PaymentService paymentService;
	
	@Autowired
	private PaymentRecoveryProperties recoveryProperties;
	
	@Autowired
	private Clock clock;
	
	private static final LocalDateTime OLD = TestClock.NOW.minusMinutes(10);
	
	private final UUID userId = UUID.randomUUID();
	private final UUID holdId = UUID.randomUUID();
	private final UUID attemptId = UUID.randomUUID();
	private long seatId;
	
	private PaymentRecoveryScheduler scheduler;
	
	private ExecutorService executor;
	
	@BeforeEach
	void setUp() {
		executor = Executors.newVirtualThreadPerTaskExecutor();
		
		seatId = testData.createAvailableSeat();
		seatService.seatHold(seatId, userId, holdId, OLD);
		paymentService.startPayment(attemptId, holdId, userId, OLD);
		
		PgClient gateway = new PgClient(
				RestClient.builder(),
				new PgProperties(
						pg.baseUrl(),
						Duration.ofSeconds(1),
						Duration.ofSeconds(5)
				),
				executor
		);
		scheduler = new PaymentRecoveryScheduler(paymentService, gateway, recoveryProperties, clock);
	}
	
	@AfterEach
	void tearDown() {
		testData.deleteSeat(seatId);
		executor.close();
	}
	
	@Test
	@DisplayName("조회 결과 승인 → SUCCEEDED, 좌석 RESERVED")
	void inquireApproved_reserves() {
		stubInquire(okJson("""
				{"paymentKey":"pk-1","status":"APPROVED","amount":10000}
				"""));

		RecoveryOutcome resolved = scheduler.recover(attemptId);

		assertThat(resolved).isEqualTo(RecoveryOutcome.RESOLVED);
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("SUCCEEDED");
		assertThat(pay.externalReference()).isEqualTo("pk-1");
		assertThat(testData.findHold(holdId).status()).isEqualTo("COMPLETED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
		
		// 스케줄러에는 사용자 정보가 없어도 예약자는 점유의 주인 검증
		assertThat(testData.findReservations(seatId))
				.singleElement()
				.extracting(ReservationRow::userId).isEqualTo(userId);
	}

	@Test
	@DisplayName("조회 결과 404 → FAILED, 좌석 AVAILABLE")
	void inquireNotFound_releases() {
		stubInquire(aResponse().withStatus(404));

		RecoveryOutcome resolved = scheduler.recover(attemptId);

		assertThat(resolved).isEqualTo(RecoveryOutcome.RESOLVED);
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("FAILED");
		assertThat(pay.failureReason()).isEqualTo("PG_ORDER_NOT_FOUND");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("AVAILABLE");
		assertThat(testData.countLiveHolds(seatId)).isZero();
	}

	@Test
	@DisplayName("조회 실패(500) → 확정 안 함, 좌석 유지, 다음 주기 대상으로 남음")
	void inquireError_staysForNextRound() {
		stubInquire(aResponse().withStatus(500));

		RecoveryOutcome resolved = scheduler.recover(attemptId);

		assertThat(resolved).isEqualTo(RecoveryOutcome.RETRY);
		assertThat(testData.findPayment(attemptId).status()).isEqualTo("UNKNOWN");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("PAYMENT_PENDING");

		LocalDateTime threshold = TestClock.NOW.minus(recoveryProperties.gracePeriod());
		assertThat(paymentService.findRecoveryTargetIds(threshold, 1000)).contains(attemptId);
	}
	
	@Test
	@DisplayName("기한 초과 + 조회 실패 → MANUAL_REVIEW, 좌석 유지, 복구 대상에서 제외")
	void overdue_escalatesToManualReview() {
		LocalDateTime stale = TestClock.NOW.minus(recoveryProperties.giveUpAfter()).minusMinutes(10);
		long staleSeatId = testData.createAvailableSeat();
		UUID staleHoldId = UUID.randomUUID();
		UUID staleAttemptId = UUID.randomUUID();

		try {
			seatService.seatHold(staleSeatId, userId, staleHoldId, stale);
			paymentService.startPayment(staleAttemptId, staleHoldId, userId, stale);
			pg.stubFor(get(urlEqualTo("/v1/payments/orders/" + staleAttemptId))
					.willReturn(aResponse().withStatus(500)));

			RecoveryOutcome outcome = scheduler.recover(staleAttemptId);

			assertThat(outcome).isEqualTo(RecoveryOutcome.ESCALATED);
			assertThat(testData.findPayment(staleAttemptId).status()).isEqualTo("MANUAL_REVIEW");
			assertThat(testData.findHold(staleHoldId).status()).isEqualTo("PAYMENT_PENDING");
			assertThat(testData.findSeat(staleSeatId).status()).isEqualTo("PAYMENT_PENDING");

			LocalDateTime threshold = TestClock.NOW.minus(recoveryProperties.gracePeriod());
			assertThat(paymentService.findRecoveryTargetIds(threshold, 1000)).doesNotContain(staleAttemptId);
		}
		finally {
			testData.deleteSeat(staleSeatId);
		}
	}

	@Test
	@DisplayName("기한 초과 건이라도 조회에 성공하면 정상 확정 (escalate보다 확정이 우선)")
	void overdue_butApproved_resolves() {
		LocalDateTime stale = TestClock.NOW.minus(recoveryProperties.giveUpAfter()).minusMinutes(10);
		long staleSeatId = testData.createAvailableSeat();
		UUID staleHoldId = UUID.randomUUID();
		UUID staleAttemptId = UUID.randomUUID();

		try {
			seatService.seatHold(staleSeatId, userId, staleHoldId, stale);
			paymentService.startPayment(staleAttemptId, staleHoldId, userId, stale);
			pg.stubFor(get(urlEqualTo("/v1/payments/orders/" + staleAttemptId))
					.willReturn(okJson("""
							{"paymentKey":"pk-late","status":"APPROVED","amount":10000}
							""")));

			RecoveryOutcome outcome = scheduler.recover(staleAttemptId);

			assertThat(outcome).isEqualTo(RecoveryOutcome.RESOLVED);
			assertThat(testData.findPayment(staleAttemptId).status()).isEqualTo("SUCCEEDED");
			assertThat(testData.findSeat(staleSeatId).status()).isEqualTo("RESERVED");
		}
		finally {
			testData.deleteSeat(staleSeatId);
		}
	}
	
	private void stubInquire(ResponseDefinitionBuilder response) {
		pg.stubFor(get(urlEqualTo("/v1/payments/orders/" + attemptId)).willReturn(response));
	}
}
