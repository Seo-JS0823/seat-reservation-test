package seat_reservation.performance.domain.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import seat_reservation.performance.domain.model.Reservation;

public interface ReservationRepository {

	Reservation save(Reservation reservation);
	
	// 내 예약 첫 페이지 (최신 확정순)
	List<Reservation> findMyFirstPage(UUID userId, int limit);
	
	// 커서(confirmedAt, reservationId)
	List<Reservation> findMyPageAfter(UUID userId, LocalDateTime confirmedAt, UUID reservationId, int limit);
}
