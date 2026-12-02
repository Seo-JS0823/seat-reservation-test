package seat_reservation.performance.infrastructure.adapter;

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
}
