package seat_reservation.performance.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;

import seat_reservation.config.IntegrationTest;
import seat_reservation.config.TestClock;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.support.SeatTestData;

@IntegrationTest
@Execution(ExecutionMode.CONCURRENT)
public class PaymentRecoveryTargetTest {

	@Autowired
	private SeatTestData testData;
	
	@Autowired
	private SessionSeatService seatService;
	
	@Autowired
	private PaymentService paymentService;
	
	private static final LocalDateTime THRESHOLD = TestClock.NOW.minusMinutes(1);
	private static final int LARGE_BATCH = 1000;
	private final UUID userId = UUID.randomUUID();
	
	private final List<Long> seatIds = new ArrayList<>();
	
	@Test
	@DisplayName("복구 대상: 기준 시각 이전의 PENDING/UNKNOWN 만")
	void findsOnlyOldPendingAndUnknown() {
		LocalDateTime old = TestClock.NOW.minusMinutes(10);
		
		UUID oldPending = startedAt(old);
		
		UUID oldUnknown = startedAt(old);
		paymentService.completePayment(oldUnknown, PaymentGatewayResult.unknown());
		
		UUID recentPending = startedAt(TestClock.NOW.minusSeconds(30));

		UUID oldSucceeded = startedAt(old);
		paymentService.completePayment(oldSucceeded, PaymentGatewayResult.succeeded("pk-1", 10_000L));
		
		UUID oldFailed = startedAt(old);
		paymentService.completePayment(oldFailed, PaymentGatewayResult.failed("CARD_LIMIT"));
		
		List<UUID> targets = paymentService.findRecoveryTargetIds(THRESHOLD, LARGE_BATCH);
		
		assertThat(targets).contains(oldPending, oldUnknown);
		assertThat(targets).doesNotContain(oldSucceeded, oldFailed, recentPending);
	}
	
	@Test
	@DisplayName("경계값: requestedAt == 기준 시각이면 대상")
	void boundary_isIncluded() {
		UUID boundary = startedAt(THRESHOLD);

		List<UUID> targets = paymentService.findRecoveryTargetIds(THRESHOLD, LARGE_BATCH);

		assertThat(targets).contains(boundary);
	}
	
	private UUID startedAt(LocalDateTime at) {
		long seatId = testData.createAvailableSeat();
		seatIds.add(seatId);
		
		UUID userId = UUID.randomUUID();
		UUID holdId = UUID.randomUUID();
		UUID attemptId = UUID.randomUUID();
		
		seatService.seatHold(seatId, userId, holdId, at);
		paymentService.startPayment(attemptId, holdId, userId, at);
		return attemptId;
	}
}
