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
import seat_reservation.performance.application.usecase.SeatHoldUsecase;
import seat_reservation.performance.domain.model.SeatSummaries;
import seat_reservation.performance.presentation.request.SeatHoldRequests.SeatCancelRequest;
import seat_reservation.performance.presentation.request.SeatHoldRequests.SeatHoldRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/session-seats")
public class SessionSeatAPI {

	private final SessionSeatService sessionSeatService;
	
	private final SeatHoldUsecase seatHoldUsecase;
	
	/*
	 * GET /api/v1/session-seats/{sessionId}
	 * 개선 전 
	 * 
	 * 1. 읽기 전용 트랜잭션 시작 → DB 커넥션 1개
	 * 2. 쿼리 1: 회차 조회 (findById) ← 회차가 존재하는지 확인하는 용도
	 * 3. 쿼리 2: 좌석 300행 조회, 컬럼 9개 전부 (UUID 2개, version 포함)
	 * 4. Hibernate가 좌석 엔티티 30개를 만들고 영속성 컨텍스트에 등록
	 * 5. 엔티티 300개 → DTO 300개로 변환
	 * 6. JSON 직렬화 후 커넥션 반납
	 * 
	 * 개선 후
	 * 
	 * 1. 읽기 전용 트랜잭션 시작 → DB 커넥션 1개
	 * 2. 쿼리 1: 좌석 300행 조회, 컬럼 5개
	 * 3. 쿼리 2: 쿼리1의 조회 결과 0건인 경우 exists 회차 존재 여부 확인 쿼리
	 * 4. JSON 직렬화 후 커넥션 반납
	 */
	@GetMapping("/{sessionId}")
	public List<SeatSummaries> getSessionSeatInfo(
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
}
