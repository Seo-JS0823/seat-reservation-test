package seat_reservation.performance.domain.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import seat_reservation.global.exception.ErrorCode;

@Getter
@RequiredArgsConstructor
public enum PaymentError implements ErrorCode {

	INVALID_PAYMENT_START(
			HttpStatus.CONFLICT,
			"결제를 시도할 수 없습니다."
	),
	
	INVALID_PAYMENT_CONFIRM(
			HttpStatus.CONFLICT,
			"결제를 확정할 수 없는 상태입니다."
	),
	
	PAYMENT_ATTEMPT_NOT_FOUND(
			HttpStatus.NOT_FOUND,
			"유효한 결제 정보를 찾을 수 없습니다."
	),
	
	;
	private final HttpStatus status;
	
	private final String message;

	@Override
	public String getCode() {
		return this.name();
	}
}
