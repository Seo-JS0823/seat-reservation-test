package seat_reservation.performance.domain.model;

public record SeatSummary(
		Long seatId,
		Integer seatNumber,
		SeatGrade grade,
		Long price,
		SeatStatus status
) {
	
}
