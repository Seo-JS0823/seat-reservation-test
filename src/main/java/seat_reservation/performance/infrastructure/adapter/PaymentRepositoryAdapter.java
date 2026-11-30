package seat_reservation.performance.infrastructure.adapter;

import java.util.Optional;
import java.util.UUID;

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

	@Override
	public Optional<Long> findSeatIdById(UUID paymentAttemptId) {
		return paymentRepo.findSeatIdById(paymentAttemptId);
	}

	@Override
	public Optional<PaymentAttempt> findByIdWithHold(UUID paymentAttemptId) {
		return paymentRepo.findByIdWithHold(paymentAttemptId);
	}

}
