package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.OptimisticLockingFailureException;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.properties.SeatProperties;
import seat_reservation.performance.application.scheduler.SeatHoldSchedulingConfig;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.SessionSeatHold;
import seat_reservation.performance.application.usecase.SeatHoldUsecase;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.model.HoldStatus;
import seat_reservation.performance.domain.model.SeatStatus;
import seat_reservation.support.FailureEvidence;
import seat_reservation.support.Outcome;
import seat_reservation.support.PostgresError;
import seat_reservation.support.ResultCode;
import seat_reservation.support.SeatTestData;
import seat_reservation.support.SeatTestData.HoldRow;
import seat_reservation.support.SeatTestData.SeatRow;
import seat_reservation.support.ServerLog;
import seat_reservation.support.StartLine;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class SeatHoldConcurrencyTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private SessionSeatService seatService;
	
	@Autowired
	private SeatHoldUsecase seatHoldUsecase;
	
	@Autowired
	private SeatProperties seatProperties;
	
	@Autowired
	private Clock clock;
	
	@Autowired
	private ApplicationContext context;
	
	@Autowired
	private ServerLog serverLog;
	
	private FailureEvidence evidence;
	
	private final UUID userA = UUID.randomUUID();
	private final UUID holdA = UUID.randomUUID();
	
	private final UUID userB = UUID.randomUUID();
	
	private long seatId;
	
	private LocalDateTime assertEndedAt;
	
	private LocalDateTime assertExpiresAt;
	
	private static final AtomicInteger running = new AtomicInteger();
	private static final AtomicInteger maxRunning = new AtomicInteger();
	
	@BeforeEach
	void setUp() {
		maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
		
		// 이 테스트에서 기록할 실패
		evidence = new FailureEvidence(
				serverLog,
				PostgresError.DEADLOCK
		);
		
		// 해당 테스트만 사용하는 좌석 할당
		seatId = testData.createAvailableSeat();
		
		assertEndedAt = TestClock.NOW.minusMinutes(1);
		assertExpiresAt = TestClock.NOW.plus(seatProperties.ttl());
		
		/*
		 * 첫 번째 흐름
		 * 
		 * userA -> ttl + 1분 전에 점유 = 1분 전에 만료된 좌석
		 */
		LocalDateTime heldAt = TestClock.NOW
				.minus(seatProperties.ttl())
				.minusMinutes(1);
		
		seatService.seatHold(seatId, userA, holdA, heldAt);
	}
	
	@AfterEach
	void tearDown() {
		testData.deleteSeat(seatId);
		running.decrementAndGet();
	}
	
	@AfterAll
	static void printMaxRunning() {
		System.out.println("최대 동시 실행 테스트 수: " + maxRunning.get());
	}
	
	@Test
	@DisplayName("출발 상태: 스케줄러 꺼짐, A의 점유는 1분 전에 만료된 채 ACTIVE")
	void startingState() {
		// 진입점(usecase, scheduler)이 받을 고정 시계 검사
		assertThat(LocalDateTime.now(clock)).isEqualTo(TestClock.NOW);
		
		// 백그라운드 스케줄러 등록되지 않았는지 검사
		assertThat(context.getBeanNamesForType(SeatHoldSchedulingConfig.class)).isEmpty();
		
		// 좌석 검사
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo("HELD");
		assertThat(seat.currentHoldId()).isEqualTo(holdA);
		assertThat(seat.version()).isEqualTo(1L);
		
		// 점유 검사
		HoldRow hold = testData.findHold(holdA);
		assertThat(hold.status()).isEqualTo("ACTIVE");
		assertThat(hold.expiresAt()).isEqualTo(assertEndedAt);
		assertThat(hold.endedAt()).isNull();
	}
	
	@Test
	@DisplayName("[혼자] 재점유: A는 EXPIRED, B가 새로 점유하고 좌석은 B를 가리킨다")
	void rehold_alone() {
		SessionSeatHold result = seatHoldUsecase.seatHold(seatId, userB);
		UUID holdB = result.holdId();
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo(SeatStatus.HELD.name());
		assertThat(seat.currentHoldId()).isEqualTo(holdB);
		assertThat(seat.version()).isEqualTo(2L);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		HoldRow b = testData.findHold(holdB);
		assertThat(b.status()).isEqualTo(HoldStatus.ACTIVE.name());
		assertThat(b.expiresAt()).isEqualTo(assertExpiresAt);
		assertThat(b.endedAt()).isNull();
		
		assertThat(testData.countLiveHolds(seatId)).isOne();
	}
	
	@Test
	@DisplayName("[혼자] 취소: 이미 만료된 점유라 RELEASED가 아니라 EXPIRED로 끝나고 좌석은 빈다")
	void cancel_alone() {
		seatHoldUsecase.cancelSeatHold(seatId, userA, holdA);
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		assertThat(seat.currentHoldId()).isNull();
		assertThat(seat.version()).isEqualTo(2L);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		assertThat(testData.countLiveHolds(seatId)).isZero();
	}
	
	@Test
	@DisplayName("[혼자] 만료 처리: A는 EXPIRED, 좌석은 빈다")
	void expire_alone() {
		boolean expired = seatService.expireSeatHold(holdA, LocalDateTime.now(clock));
		
		assertThat(expired).isTrue();
		
		SeatRow seat = testData.findSeat(seatId);
		assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		assertThat(seat.currentHoldId()).isNull();
		assertThat(seat.version()).isEqualTo(2L);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		assertThat(testData.countLiveHolds(seatId)).isZero();
	}
	
	@RepeatedTest(30)
	@DisplayName("[동시성 테스트] 재점유 vs 취소: 누가 이기든 정합성은 지켜지고, 진 쪽은 SeatException을 받는다")
	void rehold_vs_cancel(RepetitionInfo repetition) throws Exception {
		FailureEvidence.Window window = evidence.start();
		Outcome<SessionSeatHold> rehold;
		Outcome<ResultCode> cancel;
		
		try (StartLine line = new StartLine()) {
			Future<SessionSeatHold> reholdTask = line.submit(() -> seatHoldUsecase.seatHold(seatId, userB));
			Future<ResultCode> cancelTask = line.submit(() -> cancelHold(seatId, userA, holdA));
			line.go();
			
			rehold = Outcome.of(reholdTask);
			cancel = Outcome.of(cancelTask);
		}
		
		String name = "rehold-vs-cancel-%02d".formatted(repetition.getCurrentRepetition());
		saveEvidence(window, name + "-rehold", rehold);
		saveEvidence(window, name + "-cancel", cancel);
		
		SeatRow seat = testData.findSeat(seatId);
		System.out.printf(
				"[%2d회] 재점유=%s, 취소=%s, version=%d%n",
				repetition.getCurrentRepetition(),
				rehold.label(),
				cancel.label(),
				seat.version()
		);
		
		// 불변식 검증
		assertSeatInvariant(seat, testData.findLiveHoldIds(seatId));
		assertNoDeadlock("재점유", rehold);
		assertNoDeadlock("취소", cancel);
		
		// 이 경합의 기대값
		int changed = changedCount(rehold, cancel);
		assertThat(changed).as("둘 중 하나는 DB를 바꾼다.").isPositive();
		assertThat(seat.version()).isEqualTo(1 + changed);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		if (rehold.succeeded()) {
			// 재점유 반영: 좌석은 B를 가리키고 B는 NOW에 시작한 점유다
			UUID holdB = rehold.value().holdId();
			HoldRow b = testData.findHold(holdB);
			
			assertThat(seat.status()).isEqualTo(SeatStatus.HELD.name());
			assertThat(seat.currentHoldId()).isEqualTo(holdB);
			assertThat(b.status()).isEqualTo(HoldStatus.ACTIVE.name());
			assertThat(b.expiresAt()).isEqualTo(assertExpiresAt);
		}
		
		else {
			// 재점유 미반영: 취소만 반영된 빈 좌석
			assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		}
		
		String success = ResultCode.SUCCESS.code();
		assertThat(rehold.label()).isIn(
				success,
				SeatError.SEAT_HOLD_NOT_STATUS.getCode()
		);
		
		assertThat(cancel.label()).isIn(
				success,
				SeatError.SEAT_HOLDING_NOT_FOUND.getCode(),
				SeatError.SEAT_HOLD_INVALID_STATE.getCode()
		);
	}
	
	@RepeatedTest(30)
	@DisplayName("[동시성 테스트] 재점유 vs 만료 처리: 누가 이기든 정합성은 지켜지고 진 쪽은 정해진 결과만 받는다")
	void rehold_vs_expire(RepetitionInfo repetition) throws Exception {
		FailureEvidence.Window window = evidence.start();
		LocalDateTime now = LocalDateTime.now(clock);
		Outcome<SessionSeatHold> rehold;
		Outcome<ResultCode> expire;
		
		try (StartLine line = new StartLine()) {
			Future<SessionSeatHold> reholdTask = line.submit(() -> seatHoldUsecase.seatHold(seatId, userB));
			Future<ResultCode> expireTask = line.submit(() -> expireHold(holdA, now));
			line.go();
			
			rehold = Outcome.of(reholdTask);
			expire = Outcome.of(expireTask);
		}
		
		String name = "rehold-vs-expire-%02d".formatted(repetition.getCurrentRepetition());
		saveEvidence(window, name + "-rehold", rehold);
		saveEvidence(window, name + "-expire", expire);
		
		SeatRow seat = testData.findSeat(seatId);
		System.out.printf(
				"[%2d회] 재점유=%s, 만료=%s, version=%d%n",
				repetition.getCurrentRepetition(),
				rehold.label(),
				expire.label(),
				seat.version()
		);
		
		// 불변식 검증
		assertSeatInvariant(seat, testData.findLiveHoldIds(seatId));
		assertNoDeadlock("재점유", rehold);
		assertNoDeadlock("만료 처리", expire);
		
		// 이 경합의 기대값
		int changed = changedCount(rehold, expire);
		assertThat(changed).as("둘 중 하나는 DB를 바꾼다.").isPositive();
		assertThat(seat.version()).isEqualTo(1 + changed);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		if (rehold.succeeded()) {
			UUID holdB = rehold.value().holdId();
			HoldRow b = testData.findHold(holdB);
			assertThat(seat.status()).isEqualTo(SeatStatus.HELD.name());
			assertThat(seat.currentHoldId()).isEqualTo(holdB);
			assertThat(b.status()).isEqualTo(HoldStatus.ACTIVE.name());
			assertThat(b.expiresAt()).isEqualTo(assertExpiresAt);
		}
		
		else {
			assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		}
		
		assertThat(rehold.label()).isIn(ResultCode.SUCCESS.code(), SeatError.SEAT_HOLD_NOT_STATUS.getCode());
		
		if (!expire.succeeded()) {
			assertThat(expire.error()).isInstanceOf(OptimisticLockingFailureException.class);
		}
	}
	
	@RepeatedTest(30)
	@DisplayName("[동시성 테스트] 취소 vs 만료 처리: 정확히 하나만 반영된다")
	void cancel_vs_expire(RepetitionInfo repetition) throws Exception {
		FailureEvidence.Window window = evidence.start();
		LocalDateTime now = LocalDateTime.now(clock);
		Outcome<ResultCode> cancel;
		Outcome<ResultCode> expire;
		
		try (StartLine line = new StartLine()) {
			Future<ResultCode> cancelTask = line.submit(() -> cancelHold(seatId, userA, holdA));
			Future<ResultCode> expireTask = line.submit(() -> expireHold(holdA, now));
			line.go();
			
			cancel = Outcome.of(cancelTask);
			expire = Outcome.of(expireTask);
		}
		
		String name = "cancel-vs-expire-%02d".formatted(repetition.getCurrentRepetition());
		saveEvidence(window, name + "-cancel", cancel);
		saveEvidence(window, name + "-expire", expire);
		
		SeatRow seat = testData.findSeat(seatId);
		System.out.printf(
				"[%2d회] 취소=%s, 만료=%s, version=%d%n",
				repetition.getCurrentRepetition(),
				cancel.label(),
				expire.label(),
				seat.version()
		);
		
		// 불변식 검증
		assertSeatInvariant(seat, testData.findLiveHoldIds(seatId));
		assertNoDeadlock("취소", cancel);
		assertNoDeadlock("만료 처리", expire);
		
		// 이 경합의 기대값: 둘 다 좌석 비우기라 하나만 정확히 반영되고 좌석은 비어있어야 한다.
		assertThat(changedCount(cancel, expire)).as("정확히 하나만 반영된다").isOne();
		assertThat(seat.version()).isEqualTo(2L);
		assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		assertThat(cancel.label()).isIn(
				ResultCode.SUCCESS.code(),
				SeatError.SEAT_HOLDING_NOT_FOUND.getCode(),
				SeatError.SEAT_HOLD_INVALID_STATE.getCode()
		);
		
		if (!expire.succeeded()) {
			assertThat(expire.error()).isInstanceOf(OptimisticLockingFailureException.class);
		}
	}
	
	@RepeatedTest(30)
	@DisplayName("[동시성 테스트] 재점유 vs 취소 vs 만료 처리: 셋이 부딪쳐도 정합성은 지켜지고 A를 끝내는 요청은 한 번만 반영된다")
	void rehold_vs_cancel_vs_expire(RepetitionInfo repetition) throws Exception {
		FailureEvidence.Window window = evidence.start();
		LocalDateTime now = LocalDateTime.now(clock);
		Outcome<SessionSeatHold> rehold;
		Outcome<ResultCode> cancel;
		Outcome<ResultCode> expire;
		
		try (StartLine line = new StartLine()) {
			Future<SessionSeatHold> reholdTask = line.submit(() -> seatHoldUsecase.seatHold(seatId, userB));
			Future<ResultCode> cancelTask = line.submit(() -> cancelHold(seatId, userA, holdA));
			Future<ResultCode> expireTask = line.submit(() -> expireHold(holdA, now));
			line.go();
			
			rehold = Outcome.of(reholdTask);
			cancel = Outcome.of(cancelTask);
			expire = Outcome.of(expireTask);
		}
		
		String name = "three-way-%02d".formatted(repetition.getCurrentRepetition());
		saveEvidence(window, name + "-rehold", rehold);
		saveEvidence(window, name + "-cancel", cancel);
		saveEvidence(window, name + "-expire", expire);
		
		SeatRow seat = testData.findSeat(seatId);
		int changed = changedCount(rehold, cancel, expire);
		int releasedA = changedCount(cancel, expire);
		
		// 출력용
		String finalState = !rehold.succeeded()
				? "비움만"
				: releasedA == 0
						? "재점유만"
						: "비움->재점유";
		
		System.out.printf(
				"[%2d회] 재점유=%s, 취소=%s, 만료=%s, version=%d%n, 최종=%s%n",
				repetition.getCurrentRepetition(),
				rehold.label(), cancel.label(), expire.label(),
				seat.version(), finalState
		);
		
		// 불변식 검증
		assertSeatInvariant(seat, testData.findLiveHoldIds(seatId));
		assertNoDeadlock("재점유", rehold);
		assertNoDeadlock("취소", cancel);
		assertNoDeadlock("만료 처리", expire);
		
		// 이 경합의 기대값
		assertThat(releasedA)
				.as("A를 끝내는 취소/만료 중 반영되는 것은 최대 하나")
				.isLessThanOrEqualTo(1);
		
		assertThat(changed).as("셋 중 하나 이상은 DB를 바꾼다").isPositive();
		assertThat(seat.version()).isEqualTo(1 + changed);
		
		HoldRow a = testData.findHold(holdA);
		assertThat(a.status()).isEqualTo(HoldStatus.EXPIRED.name());
		assertThat(a.endedAt()).isEqualTo(assertEndedAt);
		
		if (rehold.succeeded()) {
			// 재점유 반영: A를 끝냈든 비워진 좌석을 잡았든 좌석은 B를 가리켜야 한다
			UUID holdB = rehold.value().holdId();
			HoldRow b = testData.findHold(holdB);
			assertThat(seat.status()).isEqualTo(SeatStatus.HELD.name());
			assertThat(seat.currentHoldId()).isEqualTo(holdB);
			assertThat(b.status()).isEqualTo(HoldStatus.ACTIVE.name());
			assertThat(b.expiresAt()).isEqualTo(assertExpiresAt);
		}
		
		else {
			// 재점유 미반영: 취소나 만료 중 하나만 반영된 빈 좌석
			assertThat(seat.status()).isEqualTo(SeatStatus.AVAILABLE.name());
		}
		
		String success = ResultCode.SUCCESS.code();
		assertThat(rehold.label()).isIn(success, SeatError.SEAT_HOLD_NOT_STATUS.getCode());
		assertThat(cancel.label()).isIn(
				success,
				SeatError.SEAT_HOLDING_NOT_FOUND.getCode(),
				SeatError.SEAT_HOLD_INVALID_STATE.getCode()
		);
		assertExpireContract(expire);
		
	}
	
	// 취소 요청
	private ResultCode cancelHold(long seatId, UUID userId, UUID holdId) {
		seatHoldUsecase.cancelSeatHold(seatId, userId, holdId);
		return ResultCode.SUCCESS;
	}
	
	// 만료 처리 요청
	private ResultCode expireHold(UUID holdId, LocalDateTime now) {
		return seatService.expireSeatHold(holdId, now)
				? ResultCode.SUCCESS
				: ResultCode.SKIPPED;
	}
	
	// === 불변식 검증 === //
	
	/**
	 * 좌석과 점유는 서로 맞아야 한다.
	 * - 살아있는 점유는 좌석당 최대 1개
	 * - HELD 좌석은 그 살아있는 점유를 가리킨다.
	 * - 그 밖의 좌석은 아무 점유도 가리키지 않고, 살아있는 점유도 없다.
	 */
	private static void assertSeatInvariant(SeatRow seat, List<UUID> liveHoldIds) {
		assertThat(liveHoldIds)
				.as("살아 있는 점유는 좌석당 1개")
				.hasSizeLessThanOrEqualTo(1);
		
		if (SeatStatus.HELD.name().equals(seat.status())) {
			assertThat(liveHoldIds)
					.as("HELD 좌석은 살아 있는 점유를 가리킨다")
					.containsExactly(seat.currentHoldId());
		}
		
		else {
			assertThat(seat.currentHoldId())
					.as("%s 좌석은 점유를 가리키지 않는다", seat.status())
					.isNull();
			
			assertThat(liveHoldIds)
					.as("%s 좌석에는 살아있는 점유가 없다", seat.status())
					.isEmpty();
		}
	}
	
	// 잠금 순서: 방어 코드가 예외를 감싸도 예외 체인에 데드락이 있으면 실패
	private static void assertNoDeadlock(String actor, Outcome<?> outcome) {
		assertThat(PostgresError.DEADLOCK.isCauseOf(outcome.error()))
				.as("%s 예외 체인에 데드락이 있다: %s", actor, outcome.label())
				.isFalse();
	}
	
	private void assertExpireContract(Outcome<ResultCode> expire) {
		if (!expire.succeeded()) {
			assertThat(expire.error()).isInstanceOf(OptimisticLockingFailureException.class);
		}
	}
	
	private void saveEvidence(FailureEvidence.Window window, String name, Outcome<?> outcome) throws Exception {
		window.save(name, outcome.error())
				.ifPresent(file -> System.out.println("기록 저장: " + file.toAbsolutePath()));
	}
	
	private static int changedCount(Outcome<?>... outcomes) {
		return (int) Arrays.stream(outcomes)
				.filter(Outcome::changed)
				.count();
	}
}
