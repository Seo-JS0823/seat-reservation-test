package seat_reservation.performance.domain.model;

import java.util.Set;

import seat_reservation.global.domain.StateTransition;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;

public enum HoldStatus implements StateTransition<HoldStatus> {

	// 점유시간이 남아 있고 결제를 시작할 수 있는 상태
	ACTIVE,
	
	// 연결된 결제 결과가 확정되기를 기다리는 상태
	PAYMENT_PENDING,
	
	// 연결된 결제 결과가 실패로 끝난 상태
	PAYMENT_FAILED,
	
	// 결제 성공으로 예약 전환이 완료된 상태
	COMPLETED,
	
	// 점유시간이 지나 종료된 상태
	EXPIRED,
	
	// 사용자가 직접 점유를 취소한 상태
	RELEASED,
	
	;

	@Override
	public Set<HoldStatus> allowedNextStatuses() {
		return switch (this) {
			case ACTIVE -> Set.of(PAYMENT_PENDING, EXPIRED, RELEASED);
	    case PAYMENT_PENDING -> Set.of(COMPLETED, PAYMENT_FAILED);
	    case PAYMENT_FAILED, COMPLETED, EXPIRED, RELEASED -> Set.of();
		};
	}

	@Override
	public RuntimeException invalidTransitionException() {
		return new SeatException(SeatError.SEAT_HOLD_INVALID_STATE);
	}
}
