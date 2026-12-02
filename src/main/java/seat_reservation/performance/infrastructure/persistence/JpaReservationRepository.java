package seat_reservation.performance.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import seat_reservation.performance.domain.model.Reservation;

public interface JpaReservationRepository extends JpaRepository<Reservation, UUID> {

	/**
	 * 정렬: 확정 시각 최신순, 같으면 예약 ID 역순
	 * 화면에 보여줄 공연 제목, 회차 시각까지 한 번에 가져옴
	 */
	@Query(
			"""
			SELECT r
			FROM Reservation r
			JOIN FETCH r.seat s
			JOIN FETCH s.session ss
			JOIN FETCH ss.performance
			WHERE r.userId = :userId
			ORDER BY r.confirmedAt DESC, r.reservationId DESC
			"""
	)
	List<Reservation> findMyFirstPage(
			@Param("userId") UUID userId,
			Limit limit
	);
	
	@Query(
			"""
			SELECT r
			FROM Reservation r
			JOIN FETCH r.seat s
			JOIN FETCH s.session ss
			JOIN FETCH ss.performance
			WHERE r.userId = :userId
				AND (
					r.confirmedAt < :confirmedAt
					OR (r.confirmedAt = :confirmedAt AND r.reservationId < :reservationId)
				)
			ORDER BY r.confirmedAt DESC, r.reservationId DESC
			"""
	)
	List<Reservation> findMyPageAfter(
			@Param("userId") UUID userId,
			@Param("confirmedAt") LocalDateTime confirmedAt,
			@Param("reservationId") UUID reservationId,
			Limit limit
	);

	@Query(
			"""
			SELECT r.seat.seatId
			FROM Reservation r
			WHERE r.reservationId = :reservationId
				AND r.userId = :userId
			"""
	)
	Optional<Long> findMySeatId(
			@Param("reservationId") UUID reservationId,
			@Param("userId") UUID userId
	);

	@Query(
			"""
			SELECT r
			FROM Reservation r
			JOIN FETCH r.seat s
			JOIN FETCH s.session
			WHERE r.reservationId = :reservationId
			"""
	)
	Optional<Reservation> findByIdWithSession(
			@Param("reservationId") UUID reservationId
	);
}
