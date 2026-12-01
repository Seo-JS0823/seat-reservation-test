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
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.infrastructure.client.PgClient;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.SeatTestData.PaymentRow;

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
	
	@BeforeEach
	void setUp() {
		seatId = testData.createAvailableSeat();
		seatService.seatHold(seatId, userId, holdId, OLD);
		paymentService.startPayment(attemptId, holdId, userId, OLD);
		
		PgClient gateway = new PgClient(
				RestClient.builder(),
				new PgProperties(
						pg.baseUrl(),
						Duration.ofSeconds(1),
						Duration.ofSeconds(1)
				)
		);
		scheduler = new PaymentRecoveryScheduler(paymentService, gateway, recoveryProperties, clock);
	}
	
	@AfterEach
	void tearDown() {
		testData.deleteSeat(seatId);
	}
	
	@Test
	@DisplayName("조회 결과 승인 → SUCCEEDED, 좌석 RESERVED")
	void inquireApproved_reserves() {
		stubInquire(okJson("""
				{"paymentKey":"pk-1","status":"APPROVED"}
				"""));

		boolean resolved = scheduler.recover(attemptId);

		assertThat(resolved).isTrue();
		PaymentRow pay = testData.findPayment(attemptId);
		assertThat(pay.status()).isEqualTo("SUCCEEDED");
		assertThat(pay.externalReference()).isEqualTo("pk-1");
		assertThat(testData.findHold(holdId).status()).isEqualTo("COMPLETED");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("RESERVED");
	}

	@Test
	@DisplayName("조회 결과 404 → FAILED, 좌석 AVAILABLE")
	void inquireNotFound_releases() {
		stubInquire(aResponse().withStatus(404));

		boolean resolved = scheduler.recover(attemptId);

		assertThat(resolved).isTrue();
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

		boolean resolved = scheduler.recover(attemptId);

		assertThat(resolved).isFalse();
		assertThat(testData.findPayment(attemptId).status()).isEqualTo("UNKNOWN");
		assertThat(testData.findSeat(seatId).status()).isEqualTo("PAYMENT_PENDING");

		LocalDateTime threshold = TestClock.NOW.minus(recoveryProperties.gracePeriod());
		assertThat(paymentService.findRecoveryTargetIds(threshold, 1000)).contains(attemptId);
	}
	
	private void stubInquire(ResponseDefinitionBuilder response) {
		pg.stubFor(get(urlEqualTo("/v1/payments/orders/" + attemptId)).willReturn(response));
	}
}
