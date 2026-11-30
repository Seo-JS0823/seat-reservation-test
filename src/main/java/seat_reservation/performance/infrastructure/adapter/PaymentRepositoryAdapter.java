package seat_reservation.performance.infrastructure.adapter;

import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.repository.PaymentRepository;
import seat_reservation.performance.infrastructure.persistence.JpaPaymentRepository;

@Repository
@RequiredArgsConstructor
public class PaymentRepositoryAdapter implements PaymentRepository {

	private final JpaPaymentRepository paymentRepo;

	@Override
	public PaymentAttempt save(PaymentAttempt paymentAttempt) {
		return paymentRepo.save(paymentAttempt);
	}
}
