package seat_reservation.performance.presentation;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.SessionSeatHold;
import seat_reservation.performance.application.transfer.SessionSeatInfo;
import seat_reservation.performance.application.usecase.PaymentUsecase;
import seat_reservation.performance.application.usecase.SeatHoldUsecase;
import seat_reservation.performance.presentation.request.PaymentRequests.SeatReservationRequest;
import seat_reservation.performance.presentation.request.SeatHoldRequests.SeatCancelRequest;
import seat_reservation.performance.presentation.request.SeatHoldRequests.SeatHoldRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/session-seats")
public class SessionSeatAPI {

	private final SessionSeatService sessionSeatService;
	
	private final SeatHoldUsecase seatHoldUsecase;
	
	private final PaymentUsecase paymentUsecase;
	
	// 회차별 좌석 목록 조회
	@GetMapping("/{sessionId}")
	public List<SessionSeatInfo> getSessionSeatInfo(
			@PathVariable("sessionId") Long sessionId
	) {
		return sessionSeatService.getSessionSeatInfo(sessionId);
	}
	
	// 좌석 임시 점유
	@PostMapping("/{seatId}/holds")
	public SessionSeatHold seatHold(
			@PathVariable("seatId") Long seatId,
			@RequestBody SeatHoldRequest request
	) {
		return seatHoldUsecase.seatHold(seatId, request.userId());
	}
	
	// 좌석 점유 취소
	@DeleteMapping("/{seatId}/holds/{holdId}")
	public void cancelSeatHold(
			@PathVariable("seatId") Long seatId,
			@PathVariable("holdId") UUID holdId,
			@RequestBody SeatCancelRequest request
	) {
		seatHoldUsecase.cancelSeatHold(seatId, request.userId(), holdId);
	}
	
	// 결제 및 예약 확정
	@PostMapping("/{holdId}/payments")
	public void confirmReservation(
			@PathVariable("holdId") UUID holdId,
			@RequestBody SeatReservationRequest request
	) {
		
	}
	
}
