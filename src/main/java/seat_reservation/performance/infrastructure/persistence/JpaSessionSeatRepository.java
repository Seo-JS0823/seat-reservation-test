package seat_reservation.performance.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import seat_reservation.performance.domain.model.PerformanceSession;
import seat_reservation.performance.domain.model.SessionSeat;

public interface JpaSessionSeatRepository extends JpaRepository<SessionSeat, Long> {

	List<SessionSeat> findBySession(PerformanceSession session);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query(
			"""
			SELECT s
			FROM SessionSeat s
			WHERE s.seatId = :seatId
			"""
	)
	Optional<SessionSeat> findByIdForUpdate(
			@Param("seatId") Long seatId
	);

}
