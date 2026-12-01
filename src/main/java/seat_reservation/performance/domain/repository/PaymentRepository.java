package seat_reservation.performance.domain.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import seat_reservation.performance.domain.model.PaymentAttempt;

public interface PaymentRepository {

	PaymentAttempt save(PaymentAttempt paymentAttempt);
	
	Optional<Long> findSeatIdById(UUID paymentAttemptId);

	Optional<PaymentAttempt> findByIdWithHold(UUID paymentAttemptId);
	
	List<UUID> findRecoveryTargetIds(LocalDateTime threshold, int batchSize);
}
