package seat_reservation.performance.application.transfer;

import java.util.List;

/**
 * 커서 방식 페이지 응답
 * nextCursor = null = 마지막 페이지
 */
public record CursorPage<T>(List<T> items, String nextCursor, boolean hasNext) {

}
