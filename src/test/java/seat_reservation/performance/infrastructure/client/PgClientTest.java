package seat_reservation.performance.infrastructure.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import seat_reservation.performance.application.properties.PgProperties;
import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.PaymentOutcome;

public class PgClientTest {
	private static final String CONFIRM_PATH = "/v1/payments/confirm";
	
	@RegisterExtension
	static WireMockExtension pg = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();
	
	PgClient client;
	
	private ExecutorService executor;
	
	@BeforeEach
	void setUp() {
		executor = Executors.newVirtualThreadPerTaskExecutor();
		
		PgProperties props = new PgProperties(
				pg.baseUrl(),
				Duration.ofSeconds(1),
				Duration.ofSeconds(1)
		);
		
		client = new PgClient(RestClient.builder(), props, executor);
	}
	
	@Test
	@DisplayName("APPROVED 응답 → SUCCEEDED, 요청 바디에 orderId/amount 전달")
	void approved() throws InterruptedException, ExecutionException, TimeoutException {
		String orderId = UUID.randomUUID().toString();
		stubConfirm(orderId, """
				{"paymentKey":"pk-1","orderId":"%s","amount":10000,"status":"APPROVED"}
				""".formatted(orderId));

		PaymentGatewayResult result = client.confirm(new PaymentConfirmCommand(orderId, 10_000L)).get(10, TimeUnit.SECONDS);

		assertThat(result.outcome()).isEqualTo(PaymentOutcome.SUCCEEDED);
		assertThat(result.paymentKey()).isEqualTo("pk-1");
		assertThat(result.approvedAmount()).isEqualTo(10_000L);

		// PG에 보낸 요청 확인
		pg.verify(1, postRequestedFor(urlEqualTo(CONFIRM_PATH))
				.withRequestBody(matchingJsonPath("$.orderId", equalTo(orderId)))
				.withRequestBody(matchingJsonPath("$.amount", equalTo("10000"))));
	}

	@Test
	@DisplayName("DECLINED 응답 → FAILED, failureCode 전달")
	void declined() throws InterruptedException, ExecutionException, TimeoutException {
		String orderId = UUID.randomUUID().toString();
		stubConfirm(orderId, """
				{"orderId":"%s","amount":10000,"status":"DECLINED","failureCode":"CARD_LIMIT"}
				""".formatted(orderId));

		PaymentGatewayResult result = client.confirm(new PaymentConfirmCommand(orderId, 10_000L)).get(10, TimeUnit.SECONDS);

		assertThat(result.outcome()).isEqualTo(PaymentOutcome.FAILED);
		assertThat(result.failureCode()).isEqualTo("CARD_LIMIT");
		assertThat(result.paymentKey()).isNull();
	}
	
	@Test
	@DisplayName("HTTP: 4xx → FAILED")
	void clientError_isFailed() {
		PaymentGatewayResult result = confirmWith(aResponse().withStatus(400));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.FAILED);
	}
	
	@Test
	@DisplayName("HTTP: 5xx → UNKNOWN (PG 내부에서 처리됐을 수도 있다)")
	void serverError_isUnknown() {
		PaymentGatewayResult result = confirmWith(aResponse().withStatus(500));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Network: read timeout → UNKNOWN (승인 응답이 늦게 오는 중이었을 수도 있다)")
	void readTimeout_isUnknown() {
		PaymentGatewayResult result = confirmWith(okJson(
				"""
				{"paymentKey":"pk-1","status":"APPROVED"}
				""").withFixedDelay(2_000));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Network: 연결 강제 종료 → UNKNOWN")
	void connectionReset_isUnknown() {
		PaymentGatewayResult result = confirmWith(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Payload: 200 + 빈 바디 → UNKNOWN")
	void emptyBody_isUnknown() {
		PaymentGatewayResult result = confirmWith(aResponse().withStatus(200).withHeader("Content-Type", "application/json"));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Payload: 200 + status 누락 → UNKNOWN")
	void missingStatus_isUnknown() {
		PaymentGatewayResult result = confirmWith(okJson(
				"""
				{"paymentKey":"pk-1"}
				"""
		));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Payload: APPROVED 인데 amount 없음 → 검증 불가, UNKNOWN 처리")
	void approvedWithoutAmount_isUnknown() {
		PaymentGatewayResult result = confirmWith(okJson(
				"""
				{"paymentKey":"pk-1","status":"APPROVED"}
				"""
		));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Inquire: 조회 APPROVED → SUCCEEDED")
	void inquire_approved() {
		PaymentGatewayResult result = inquireWith(okJson(
				"""
				{"paymentKey":"pk-1","status":"APPROVED","amount":10000}
				"""
		));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.SUCCEEDED);
		assertThat(result.paymentKey()).isEqualTo("pk-1");
		assertThat(result.approvedAmount()).isEqualTo(10_000L);
	}
	
	@Test
	@DisplayName("Inquire: 조회 DECLINED → FAILED")
	void inquire_declined() {
		PaymentGatewayResult result = inquireWith(okJson(
				"""
				{"status":"DECLINED","failureCode":"CARD_DECLINED"}
				"""
		));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.FAILED);
		assertThat(result.failureCode()).isEqualTo("CARD_DECLINED");
	}
	
	@Test
	@DisplayName("Inquire: 조회 404 → FAILED (PG가 주문을 받은 적 없음)")
	void inquire_notFound_isFailed() {
		PaymentGatewayResult result = inquireWith(aResponse().withStatus(404));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.FAILED);
		assertThat(result.failureCode()).isEqualTo("PG_ORDER_NOT_FOUND");
	}
	
	@Test
	@DisplayName("Inquire: 조회 401 → UNKNOWN (조회 거부는 결제 결과가 아님)")
	void inquire_unauthorized_isUnknown() {
		PaymentGatewayResult result = inquireWith(aResponse().withStatus(401));
		
		assertThat(result.outcome()).isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	@Test
	@DisplayName("Inquire: 조회 500 → UNKNOWN (다음 주기에 재시도)")
	void inquire_serverErrorOrTimeout_inUnknown() {
		assertThat(inquireWith(aResponse().withStatus(500)).outcome())
				.isEqualTo(PaymentOutcome.UNKNOWN);
		
		assertThat(inquireWith(okJson(
				"""
				{"paymentKey":"pk-1","status":"APPROVED"}
				""").withFixedDelay(2_000)).outcome())
				.isEqualTo(PaymentOutcome.UNKNOWN);
	}
	
	private void stubConfirm(String orderId, String jsonBody) {
		pg.stubFor(post(urlEqualTo(CONFIRM_PATH))
				.withRequestBody(matchingJsonPath("$.orderId", equalTo(orderId)))
				.willReturn(okJson(jsonBody)));
	}
	
	private PaymentGatewayResult confirmWith(ResponseDefinitionBuilder response) {
		String orderId = UUID.randomUUID().toString();
		pg.stubFor(post(urlEqualTo(CONFIRM_PATH))
				.withRequestBody(matchingJsonPath("$.orderId", equalTo(orderId)))
				.willReturn(response));
		
		return client.confirm(new PaymentConfirmCommand(orderId, 10_000L))
				.orTimeout(10, TimeUnit.SECONDS)
				.join();
	}
	
	private PaymentGatewayResult inquireWith(ResponseDefinitionBuilder response) {
		String orderId = UUID.randomUUID().toString();
		pg.stubFor(get(urlEqualTo("/v1/payments/orders/" + orderId))
				.willReturn(response));
		
		return client.inquire(orderId)
				.orTimeout(10, TimeUnit.SECONDS)
				.join();
	}
}
