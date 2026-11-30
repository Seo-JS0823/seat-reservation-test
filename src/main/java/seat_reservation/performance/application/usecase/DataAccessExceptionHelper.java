package seat_reservation.performance.application.usecase;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

public final class DataAccessExceptionHelper {
	
	private static final String LIVE_HOLD_INDEX = "uk_seat_holds_live_seat";

	public static boolean isLiveHoldConflict(DataIntegrityViolationException e) {
		Throwable cause = e;
		
		while (cause != null) {
			// 현재 단계의 예외 확인
			if (cause instanceof ConstraintViolationException cve) {
				return LIVE_HOLD_INDEX.equals(cve.getConstraintName());
			}
			
			// 다음 단계의 예외로 이동
			cause = cause.getCause();
		}
		
		return false;
	}
}
