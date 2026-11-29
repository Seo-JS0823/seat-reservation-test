package seat_reservation.performance.domain.model;

public enum PaymentStatus {

	PENDING,		// 결제 요청후 결과를 적용하지 않은 상태
	
	SUCCEEDED,	// 결제가 성공한 상태
	
	FAILED,			// 결제가 명시적으로 실패한 상태
	
	UNKNOWN,		// 타임아웃 등으로 결제 결과를 알 수 없는 상태
	
	
}
