package seat_reservation.performance.application.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.properties.ReservationProperties;
import seat_reservation.performance.application.transfer.ReservationCancelResponse;
import seat_reservation.performance.domain.exception.ReservationError;
import seat_reservation.performance.domain.exception.ReservationException;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;
import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.repository.ReservationRepository;
import seat_reservation.performance.domain.repository.SeatRepository;

@Service
@RequiredArgsConstructor
public class ReservationService {

	private final ReservationRepository reservationRepo;
	
	private final SeatRepository seatRepo;
	
	private final ReservationProperties reservationProperties;
	
	private final Clock clock;
	
	/**
	 * 락 순서 (결제 확정과 같음)
	 * 1. SessionSeat 좌석행 (비관적 락)
	 * 2. Reservation + 회차 조회
	 * 
	 * 남의 예약 / 없는 예약은 똑같이 404 (좌석 락도 잡지 않음)
	 */
	@Transactional
	public ReservationCancelResponse cancel(UUID reservationId, UUID userId) {
		Long seatId = reservationRepo.findMySeatId(reservationId, userId)
				.orElseThrow(() -> new ReservationException(ReservationError.RESERVATION_NOT_FOUND));
		
		seatRepo.findByIdForUpdate(seatId)
				.orElseThrow(() -> new SeatException(SeatError.SESSION_SEAT_NOT_FOUND));
		
		Reservation reservation = reservationRepo.findByIdWithSession(reservationId)
				.orElseThrow(() -> new ReservationException(ReservationError.RESERVATION_NOT_FOUND));
		
		reservation.cancel(LocalDateTime.now(clock), reservationProperties.cancelDeadline());
		
		return ReservationCancelResponse.of(reservation);
	}
}