package seat_reservation.performance.domain.model;

import java.util.EnumSet;
import java.util.Set;

import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;

public enum PaymentStatus {

	PENDING,        // 결제 요청후 결과를 적용하지 않은 상태
	
	SUCCEEDED,      // 결제가 성공한 상태
	
	FAILED,         // 결제가 명시적으로 실패한 상태
	
	UNKNOWN,        // 타임아웃 등으로 결제 결과를 알 수 없는 상태
	
	MANUAL_REVIEW,  // 결제 결과를 제한된 시간동안 확인을 하지 못했을 때 관리자 수동 처리를 위한 상태
	
	;
	
	private Set<PaymentStatus> allowedNextStatuses;
	
	static {
		PENDING.allowedNextStatuses = EnumSet.of(SUCCEEDED, FAILED, UNKNOWN);
		UNKNOWN.allowedNextStatuses = EnumSet.of(MANUAL_REVIEW);
		MANUAL_REVIEW.allowedNextStatuses = EnumSet.of(SUCCEEDED, FAILED);
		SUCCEEDED.allowedNextStatuses = EnumSet.noneOf(PaymentStatus.class);
		FAILED.allowedNextStatuses = EnumSet.noneOf(PaymentStatus.class);
	}
	
	public boolean canTransitionTo(PaymentStatus nextStatus) {
		if (nextStatus == null) {
			return false;
		}
		
		return allowedNextStatuses.contains(nextStatus);
	}
	
	public PaymentStatus transitionTo(PaymentStatus nextStatus) {
		if (!canTransitionTo(nextStatus)) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_CONFIRM);
		}
		return nextStatus;
	}
	
	public boolean isTerminal() {
		return allowedNextStatuses.isEmpty();
	}
}
