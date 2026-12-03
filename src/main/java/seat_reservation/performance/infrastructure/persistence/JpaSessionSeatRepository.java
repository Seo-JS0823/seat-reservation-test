package seat_reservation.performance.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import seat_reservation.performance.domain.model.SessionSeat;
import seat_reservation.performance.domain.model.SeatSummary;

public interface JpaSessionSeatRepository extends JpaRepository<SessionSeat, Long> {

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

	@Query(
			"""
			SELECT new seat_reservation.performance.domain.model.SeatSummaries(
					s.seatId, s.seatNumber, s.grade, s.price, s.status
			)
			FROM SessionSeat s
			WHERE s.session.sessionId = :sessionId
			ORDER BY s.seatNumber
			"""
	)
	List<SeatSummary> findSeatsBySession(
			@Param("sessionId") Long sessionId
	);

}
