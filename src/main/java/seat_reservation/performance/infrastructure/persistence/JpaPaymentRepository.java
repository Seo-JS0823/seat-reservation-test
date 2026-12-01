package seat_reservation.performance.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import seat_reservation.performance.domain.model.PaymentAttempt;
import seat_reservation.performance.domain.model.PaymentStatus;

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

	@Query(
			"""
			SELECT pa.paymentAttemptId
			FROM PaymentAttempt pa
			WHERE pa.status IN :statuses
				AND pa.requestedAt <= :threshold
			ORDER BY pa.requestedAt, pa.paymentAttemptId
			"""
	)
	List<UUID> findRecoveryTargetIds(
			@Param("statuses") List<PaymentStatus> statuses,
			@Param("threshold") LocalDateTime threshold,
			Limit limit
	);
}
