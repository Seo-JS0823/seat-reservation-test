package seat_reservation.global.exception;

import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;

public final class DataAccessExceptionHelper {
	
	public static final String LIVE_HOLD_INDEX = "uk_seat_holds_live_seat";

	public static final String LIVE_PAYMENT_ATTEMPT = "uk_payment_attempts_live_hold";
	
	private DataAccessExceptionHelper() {}
	
	public static boolean isUniqueViolation(DataIntegrityViolationException e, String constraintName) {
		Throwable cause = e;
		
		while (cause != null) {
			if (cause instanceof PSQLException psql) {
				ServerErrorMessage serverError = psql.getServerErrorMessage();
				
				return serverError != null
						&& PSQLState.UNIQUE_VIOLATION.getState().equals(serverError.getSQLState())
						&& constraintName.equals(serverError.getConstraint());
			}
			
			cause = cause.getCause();
		}
		
		return false;
	}
	
}
