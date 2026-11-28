package seat_reservation.support;

import seat_reservation.global.exception.BusinessException;

public class ConcurrentTaskSupport {

	private static final long TIMEOUT_SECONDS = 10L;
	
	private ConcurrentTaskSupport() {}
	
	/**
	 * 실행 결과를 문자열로 표현한다.
	 */
	public static final String label(Throwable error) {
		if (error == null) {
			return ResultCode.SUCCESS.code();
		}
		
		if (error instanceof BusinessException bx) {
			return bx.getError().getCode();
		}
		
		String sqlError = classifySqlException(error);
		
		if (sqlError != null) {
			return sqlError;
		}
		
		return error.getClass().getSimpleName();
	}
	
	private static final String classifySqlException(Throwable error) {
		return DBMSError.sqlStateOf(error)
				.map(state -> DBMSError.find(state, PostgresError.values())
						.map(DBMSError::label)
						.orElse("SQL 예외(" + state + ")"))
				.orElse(null);
	}
}
