package seat_reservation.performance.presentation;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.service.ReservationReader;
import seat_reservation.performance.application.transfer.CursorPage;
import seat_reservation.performance.application.transfer.ReservationSummary;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reservations")
public class ReservationAPI {

	private final ReservationReader reservationReader;
	
	@GetMapping
	public CursorPage<ReservationSummary> getMyReservations(
			@RequestHeader("X-User-Id") UUID userId,
			@RequestParam(name = "cursor", required = false) String cursor,
			@RequestParam(name = "size", defaultValue = "20") int size
	) {
		return reservationReader.getMyReservations(userId, cursor, size);
	}
}
