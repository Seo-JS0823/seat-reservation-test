package seat_reservation.performance.domain.repository;

import seat_reservation.performance.domain.model.Reservation;

public interface ReservationRepository {

	Reservation save(Reservation reservation);
}
