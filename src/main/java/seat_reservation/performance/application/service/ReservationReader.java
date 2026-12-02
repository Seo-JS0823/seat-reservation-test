package seat_reservation.performance.application.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.transfer.CursorPage;
import seat_reservation.performance.application.transfer.ReservationCursor;
import seat_reservation.performance.application.transfer.ReservationSummary;
import seat_reservation.performance.domain.model.Reservation;
import seat_reservation.performance.domain.repository.ReservationRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationReader {

	public static final int MAX_PAGE_SIZE = 50;
	
	private final ReservationRepository reservationRepo;
	
	/**
	 * 내 예약 목록 (최신 확정순, 취소된 예약 포함)
	 * cursor가 없으면 첫 페이지
	 */
	public CursorPage<ReservationSummary> getMyReservations(UUID userId, String cursor, int size) {
		int pageSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
		
		// 한 건 더 조회 => 다음 페이지가 있는지 판단 (Count 쿼리 X)
		int fetchSize = pageSize + 1;
		
		List<Reservation> rows;
		
		if (cursor == null || cursor.isBlank()) {
			rows = reservationRepo.findMyFirstPage(userId, fetchSize);
		}
		else {
			ReservationCursor after = ReservationCursor.decode(cursor);
			rows = reservationRepo.findMyPageAfter(userId, after.confirmedAt(), after.reservationId(), fetchSize);
		}
		
		boolean hasNext = rows.size() > pageSize;
		List<Reservation> page = hasNext ? rows.subList(0, pageSize) : rows;
		
		String nextCursor = hasNext
				? ReservationCursor.of(page.getLast()).encode()
				: null;
		
		List<ReservationSummary> items = page.stream()
				.map(ReservationSummary::of)
				.toList();
		
		return new CursorPage<>(items, nextCursor, hasNext);
	}
}
