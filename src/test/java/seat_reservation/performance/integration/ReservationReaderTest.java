package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.CommonError;
import seat_reservation.performance.application.service.ReservationReader;
import seat_reservation.performance.application.transfer.CursorPage;
import seat_reservation.performance.application.transfer.ReservationSummary;
import seat_reservation.performance.domain.model.ReservationStatus;
import seat_reservation.performance.domain.model.SeatGrade;
import seat_reservation.support.SeatTestData;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class ReservationReaderTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private ReservationReader reservationReader;
	
	private final UUID userId = UUID.randomUUID();
	
	private final List<Long> seatIds = new ArrayList<>();
	
	@AfterEach
	void tearDown() {
		seatIds.forEach(testData::deleteSeat);
	}
	
	@Test
	@DisplayName("최신 확정순으로 size만큼, 다음 페이지는 nextCursor로 이어서, 마지막 페이지는 nextCursor 없음")
	void pages_newestFirst() {
		UUID oldest = reservationAt(userId, TestClock.NOW.minusHours(3));
		UUID middle = reservationAt(userId, TestClock.NOW.minusHours(2));
		UUID newest = reservationAt(userId, TestClock.NOW.minusHours(1));
		
		CursorPage<ReservationSummary> first = reservationReader.getMyReservations(userId, null, 2);
		
		assertThat(first.items()).extracting(ReservationSummary::reservationId).containsExactly(newest, middle);
		assertThat(first.hasNext()).isTrue();
		assertThat(first.nextCursor()).isNotBlank();
		
		CursorPage<ReservationSummary> second = reservationReader.getMyReservations(userId, first.nextCursor(), 2);
		
		assertThat(second.items()).extracting(ReservationSummary::reservationId).containsExactly(oldest);
		assertThat(second.hasNext()).isFalse();
		assertThat(second.nextCursor()).isNull();
	}
	
	@Test
	@DisplayName("확정 시각이 모두 같아도 페이지를 넘기며 빠짐/중복 없이 전부 한 번씩")
	void sameConfirmedAt_noSkipNoDuplicate() {
		List<UUID> created = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			created.add(reservationAt(userId, TestClock.NOW));
		}
		
		List<UUID> seen = new ArrayList<>();
		String cursor = null;
		int pages = 0;
		
		do {
			CursorPage<ReservationSummary> page = reservationReader.getMyReservations(userId, cursor, 2);
			page.items().forEach(item -> seen.add(item.reservationId()));
			cursor = page.nextCursor();
			pages++;
		} while (cursor != null && pages < 10);
		
		assertThat(pages).isEqualTo(3);   // 2 + 2 + 1
		assertThat(seen).hasSize(5).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(created);
	}
	
	@Test
	@DisplayName("내 예약만, 화면 정보(공연 제목, 회차 시각, 스냅샷) 포함")
	void onlyMine_withDisplayFields() {
		UUID mine = reservationAt(userId, TestClock.NOW);
		reservationAt(UUID.randomUUID(), TestClock.NOW);   // 다른 사용자
		
		CursorPage<ReservationSummary> page = reservationReader.getMyReservations(userId, null, 20);
		
		assertThat(page.items()).singleElement().satisfies(item -> {
			assertThat(item.reservationId()).isEqualTo(mine);
			assertThat(item.performanceTitle()).startsWith("동시성 테스트 공연 ");
			assertThat(item.sessionStartAt()).isEqualTo(TestClock.NOW.plusDays(30));
			assertThat(item.seatNumber()).isEqualTo(1);
			assertThat(item.grade()).isEqualTo(SeatGrade.VIP);
			assertThat(item.price()).isEqualTo(10_000L);
			assertThat(item.status()).isEqualTo(ReservationStatus.CONFIRMED);
			assertThat(item.confirmedAt()).isEqualTo(TestClock.NOW);
		});
		assertThat(page.hasNext()).isFalse();
	}
	
	@Test
	@DisplayName("해석할 수 없는 커서는 INVALID_CURSOR")
	void invalidCursor() {
		assertThatThrownBy(() -> reservationReader.getMyReservations(userId, "not-a-cursor", 20))
				.isInstanceOf(BusinessException.class)
				.extracting("error").isEqualTo(CommonError.BAD_REQUEST);
	}
	
	// 좌석 하나에 CONFIRMED 예약 하나 (좌석당 CONFIRMED 1건 제약 때문에 예약마다 새 좌석)
	private UUID reservationAt(UUID owner, LocalDateTime confirmedAt) {
		long seatId = testData.createAvailableSeat();
		seatIds.add(seatId);
		
		return testData.createReservation(seatId, owner, confirmedAt);
	}
}