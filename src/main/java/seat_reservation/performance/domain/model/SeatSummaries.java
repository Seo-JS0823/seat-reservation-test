package seat_reservation.performance.domain.model;

public record SeatSummaries(
		Long seatId,
		Integer seatNumber,
		SeatGrade grade,
		Long price,
		SeatStatus status
) {
	
}
