package seat_reservation.performance.infrastructure.persistence;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import seat_reservation.performance.domain.model.Reservation;

public interface JpaReservationRepository extends JpaRepository<Reservation, UUID> {

}
