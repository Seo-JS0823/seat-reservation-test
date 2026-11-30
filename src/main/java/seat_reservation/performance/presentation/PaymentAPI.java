package seat_reservation.performance.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.usecase.PaymentUsecase;
import seat_reservation.performance.domain.model.PaymentResponse;
import seat_reservation.performance.presentation.request.PaymentRequests.PaymentStartRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/payments")
public class PaymentAPI {

	private final PaymentUsecase paymentUsecase;
	
	@PostMapping
	public ResponseEntity<PaymentResponse> pay(
			@RequestBody PaymentStartRequest request
	) {
		PaymentResponse response = paymentUsecase.start(request.holdId(), request.userId());
		
		return switch (response.status()) {
			case SUCCEEDED, FAILED -> ResponseEntity.ok(response);
			case PROCESSING -> ResponseEntity.accepted().body(response);
		};
	}
}
