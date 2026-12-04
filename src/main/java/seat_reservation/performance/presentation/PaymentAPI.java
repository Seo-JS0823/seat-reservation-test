package seat_reservation.performance.presentation;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.usecase.PaymentUsecase;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.presentation.request.PaymentRequests.PaymentStartRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/payments")
public class PaymentAPI {

	private final PaymentUsecase paymentUsecase;
	
	private final PaymentService paymentService;
	
	@PostMapping
	public CompletableFuture<ResponseEntity<PaymentResponse>> pay(
			@RequestBody PaymentStartRequest request
	) {
		return paymentUsecase.start(request.holdId(), request.userId())
				.thenApply(response -> 
						switch (response.status()) {
								case SUCCEEDED, FAILED -> ResponseEntity.ok(response);
								case PROCESSING -> ResponseEntity.accepted().body(response);
						}
				);
	}
	
	@GetMapping("/{paymentAttemptId}")
	public PaymentResponse getPayment(
			@PathVariable("paymentAttemptId") UUID paymentAttemptId,
			@RequestHeader("X-User-Id") UUID userId
	) {
		return paymentService.getPayment(paymentAttemptId, userId);
	}
}
