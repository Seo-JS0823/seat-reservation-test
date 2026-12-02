package seat_reservation.performance.domain.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import seat_reservation.global.exception.ErrorCode;

@Getter
@RequiredArgsConstructor
public enum ReservationError implements ErrorCode {

	RESERVATION_NOT_FOUND(
			HttpStatus.NOT_FOUND,
			"예약을 찾을 수 없습니다."
	),
	
	RESERVATION_CANCEL_DEADLINE_PASSED(
			HttpStatus.CONFLICT,
			"취소 가능한 시간이 지났습니다."
	),
	
	INVALID_RESERVATION_STATE(
			HttpStatus.CONFLICT,
			"예약을 처리할 수 없는 상태입니다."
	),
	
	;
	private final HttpStatus status;
	
	private final String message;
	
	@Override
	public String getCode() {
		return this.name();
	}
}
