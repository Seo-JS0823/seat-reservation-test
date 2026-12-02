package seat_reservation.performance.presentation;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.service.ReservationReader;
import seat_reservation.performance.application.service.ReservationService;
import seat_reservation.performance.application.transfer.CursorPage;
import seat_reservation.performance.application.transfer.ReservationCancelResponse;
import seat_reservation.performance.application.transfer.ReservationSummary;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reservations")
public class ReservationAPI {

	private final ReservationReader reservationReader;
	
	private final ReservationService reservationService;
	
	@GetMapping
	public CursorPage<ReservationSummary> getMyReservations(
			@RequestHeader("X-User-Id") UUID userId,
			@RequestParam(name = "cursor", required = false) String cursor,
			@RequestParam(name = "size", defaultValue = "20") int size
	) {
		return reservationReader.getMyReservations(userId, cursor, size);
	}
	
	@PostMapping("/{reservationId}/cancel")
	public ReservationCancelResponse cancel(
			@PathVariable("reservationId") UUID reservationId,
			@RequestHeader("X-User-Id") UUID userId
	) {
		return reservationService.cancel(reservationId, userId);
	}
}
