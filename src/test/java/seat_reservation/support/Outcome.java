package seat_reservation.support;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 동시에 실행한 작업 하나의 결과: 값 또는 예외
 */
public record Outcome<T>(T value, Throwable error) {

	private static final long TIMEOUT_SECONDS = 10L;
	
	public static <T> Outcome<T> of(Future<T> task) throws InterruptedException, TimeoutException {
		try {
			return new Outcome<>(task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS), null);
		} catch (ExecutionException e) {
			return new Outcome<>(null, e.getCause());
		}
	}
	
	/**
	 * 예외 없이 끝났는가?
	 */
	public boolean succeeded() {
		return error == null;
	}
	
	/**
	 * DB를 바꿨는가?
	 */
	public boolean changed() {
		return succeeded() && value != ResultCode.SKIPPED;
	}
	
	/**
	 * 출력과 단언에 쓰는 단어
	 */
	public String label() {
		if (!succeeded()) {
			return ConcurrentTaskSupport.label(error);
		}
		
		return value instanceof ResultCode code
				? code.code()
				: ResultCode.SUCCESS.code();
	}
}
