package seat_reservation.performance.infrastructure.adapter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.repository.ReservationRepository;
import seat_reservation.performance.infrastructure.persistence.JpaReservationRepository;

@Repository
@RequiredArgsConstructor
public class ReservationRepositoryAdapter implements ReservationRepository {

	private final JpaReservationRepository reservationRepo;

	@Override
	public Reservation save(Reservation reservation) {
		return reservationRepo.save(reservation);
	}

	@Override
	public List<Reservation> findMyFirstPage(UUID userId, int limit) {
		return reservationRepo.findMyFirstPage(userId, Limit.of(limit));
	}

	@Override
	public List<Reservation> findMyPageAfter(UUID userId, LocalDateTime confirmedAt, UUID reservationId, int limit) {
		return reservationRepo.findMyPageAfter(userId, confirmedAt, reservationId, Limit.of(limit));
	}

	@Override
	public Optional<Long> findMySeatId(UUID reservationId, UUID userId) {
		return reservationRepo.findMySeatId(reservationId, userId);
	}

	@Override
	public Optional<Reservation> findByIdWithSession(UUID reservationId) {
		return reservationRepo.findByIdWithSession(reservationId);
	}
}
