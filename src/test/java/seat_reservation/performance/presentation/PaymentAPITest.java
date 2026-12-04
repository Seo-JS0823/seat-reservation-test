package seat_reservation.performance.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.transfer.PaymentResponseStatus;
import seat_reservation.performance.application.usecase.PaymentUsecase;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.model.PaymentResponse;

@WebMvcTest(PaymentAPI.class)
public class PaymentAPITest {

	@Autowired
	private MockMvcTester mvc;
	
	@MockitoBean
	private PaymentUsecase paymentUsecase;
	
	@MockitoBean
	private PaymentService paymentService;
	
	private final UUID attemptId = UUID.randomUUID();
	private final UUID userId = UUID.randomUUID();
	
	@Test
	@DisplayName("GET: 처리 중이어도 200, body.status = PROCESSING")
	void get_processing_200() {
		given(paymentService.getPayment(attemptId, userId))
				.willReturn(PaymentResponse.processing(attemptId));
		
		assertThat(mvc.get().uri("/api/v1/payments/{id}", attemptId).header("X-User-Id", userId))
				.hasStatusOk()
				.bodyJson()
				.extractingPath("$.status").isEqualTo("PROCESSING");
	}
	
	@Test
	@DisplayName("GET: 남의/없는 결제 404 code = PAYMENT_ATTEMPT_NOT_FOUND")
	void get_notFound_404() {
		given(paymentService.getPayment(attemptId, userId))
				.willThrow(new PaymentException(PaymentError.PAYMENT_ATTEMPT_NOT_FOUND));
		
		assertThat(mvc.get().uri("/api/v1/payments/{id}", attemptId).header("X-User-Id", userId))
				.hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("PAYMENT_ATTEMPT_NOT_FOUND");
	}
	
	@Test
	@DisplayName("GET: X-User-ID 헤더 없음 400 서비스는 호출되지 않음")
	void get_missingHeader_400() {
		assertThat(mvc.get().uri("/api/v1/payments/{id}", attemptId))
				.hasStatus(HttpStatus.BAD_REQUEST);
		
		then(paymentService).shouldHaveNoInteractions();
	}
	
	@Test
	@DisplayName("GET: 경로의 ID가 UUID 형식이 아님 400")
	void get_invalidId_400() {
		assertThat(mvc.get().uri("/api/v1/payments/not-a-uuid").header("X-User-Id", userId))
				.hasStatus(HttpStatus.BAD_REQUEST);
	}
	
	@Test
	@DisplayName("POST: 결과 미확정이면 202, 확정이면 200")
	void post_statusMapping() {
		String body = """
				{"holdId":"%s","userId":"%s"}
				""".formatted(UUID.randomUUID(), userId);

		given(paymentUsecase.start(any(), any())).willReturn(
				CompletableFuture.completedFuture(PaymentResponse.processing(attemptId))
		);

		assertThat(mvc.post().uri("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus(HttpStatus.ACCEPTED);

		given(paymentUsecase.start(any(), any())).willReturn(
				CompletableFuture.completedFuture(new PaymentResponse(attemptId, PaymentResponseStatus.SUCCEEDED, null))
		);

		assertThat(mvc.post().uri("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatusOk()
				.bodyJson()
				.extractingPath("$.status").isEqualTo("SUCCEEDED");
	}
}
