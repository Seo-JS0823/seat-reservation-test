package seat_reservation.performance.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import seat_reservation.performance.domain.model.PaymentAttempt;

public interface JpaPaymentRepository extends JpaRepository<PaymentAttempt, UUID> {

	@Query(
			"""
			SELECT s.seatId
			FROM PaymentAttempt pa
			JOIN pa.hold h
			JOIN h.seat s
			WHERE pa.paymentAttemptId = :paymentAttemptId
			"""
	)
	Optional<Long> findSeatIdById(
			@Param("paymentAttemptId") UUID paymentAttemptId
	);

	@Query(
			"""
			SELECT pa
			FROM PaymentAttempt pa
			JOIN FETCH pa.hold
			WHERE pa.paymentAttemptId = :paymentAttemptId
			"""
	)
	Optional<PaymentAttempt> findByIdWithHold(
			@Param("paymentAttemptId") UUID paymentAttemptId
	);

}
