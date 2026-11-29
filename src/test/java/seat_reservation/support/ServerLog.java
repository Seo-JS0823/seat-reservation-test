package seat_reservation.support;

import java.util.Set;

/**
 * DB 서버 로그를 읽는 인터페이스
 */
public interface ServerLog {

	/**
	 * 지금까지 쌓인 로그의 위치
	 */
	int position();
	
	/**
	 * position 이후에 쌓인 로그
	 */
	String since(int position);
	
	/**
	 * 로그에 해당 오류가 들어 있는지
	 */
	boolean hasReport(String log, DBMSError error);
	
	/**
	 * 실패 예외가 가리키는 DB 세션 번호. 모르면 빈 집합 반환
	 */
	Set<String> sessionsOf(Throwable failure);
	
	/**
	 * 로그에서 해당 세션들의 줄만 남긴다. 세션이 비어있으면 그대로다
	 */
	String linesOf(String log, Set<String> sessions);
}
