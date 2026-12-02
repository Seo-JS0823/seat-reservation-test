package seat_reservation.support;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

import lombok.RequiredArgsConstructor;
import seat_reservation.config.TestClock;

@TestComponent
@RequiredArgsConstructor
public class SeatTestData {

	private final JdbcTemplate jdbc;
	
	public record SeatRow(String status, UUID currentHoldId, long version) {}
	
	public record HoldRow(String status, LocalDateTime expiresAt, LocalDateTime endedAt) {}
	
	public record PaymentRow(String status, long amount, LocalDateTime resolvedAt, String failureReason, String externalReference) {}
	
	public record ReservationRow(UUID reservationId, UUID userId, UUID paymentAttemptId, int seatNumber, String grade, long price, String status, LocalDateTime confirmedAt) {}
	
	public record ReservationStateRow(String status, LocalDateTime cancelledAt) {}
	
	public long createAvailableSeat() {
		return createAvailableSeat(TestClock.NOW.plusDays(30));
	}
	
	// 공연, 회차, 좌석 (AVAILABLE)을 만들고 좌석 ID를 돌려준다.
	public long createAvailableSeat(LocalDateTime sessionStartAt) {
		long id = newId();
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.performances (performance_id, title)
				VALUES (?, ?)
				""", id, "동시성 테스트 공연 " + id
		);
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.performance_sessions (session_id, performance_id, start_at)
				VALUES (?, ?, ?)
				""", id, id, sessionStartAt
		);
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.session_seats (seat_id, session_id, seat_number, grade, price, status)
				VALUES (?, ?, 1, 'VIP', 10000, 'AVAILABLE')
				""", id, id
		);
		
		return id;
	}
	
	// 좌석의 살아 있는 점유 수 조회
	public long countLiveHolds(long seatId) {
		return jdbc.queryForObject(
				"""
				SELECT count(*)
				FROM seat_reservation.seat_holds
				WHERE seat_id = ?
					AND status IN ('ACTIVE', 'PAYMENT_PENDING')
				""", Long.class, seatId
		);
	}
	
	public void deleteSeat(long seatId) {
		jdbc.update(
				"""
				DELETE FROM seat_reservation.reservations WHERE seat_id = ?
				""", seatId
		);
		
		jdbc.update(
				"""
				DELETE FROM seat_reservation.payment_attempts
				WHERE hold_id IN (SELECT hold_id FROM seat_reservation.seat_holds WHERE seat_id = ?)
				""", seatId
		);
		jdbc.update(
				"""
				DELETE FROM seat_reservation.seat_holds WHERE seat_id = ?
				""", seatId
		);
		
		jdbc.update(
				"""
				DELETE FROM seat_reservation.session_seats WHERE seat_id = ?
				""", seatId
		);
		
		jdbc.update(
				"""
				DELETE FROM seat_reservation.performance_sessions WHERE session_id = ?
				""", seatId
		);
		
		jdbc.update(
				"""
				DELETE FROM seat_reservation.performances WHERE performance_id = ?
				""", seatId
		);
	}
	
	public List<UUID> findLiveHoldIds(long seatId) {
		return jdbc.queryForList(
				"""
				SELECT hold_id
				FROM seat_reservation.seat_holds
				WHERE seat_id = ?
					AND status IN ('ACTIVE', 'PAYMENT_PENDING')
				""", UUID.class, seatId
		);
	}
	
	public SeatRow findSeat(long seatId) {
		return jdbc.queryForObject(
				"""
				SELECT status, current_hold_id, version
				FROM seat_reservation.session_seats
				WHERE seat_id = ?
				""",
				(rs, rowNum) -> new SeatRow(
						rs.getString("status"),
						rs.getObject("current_hold_id", UUID.class),
						rs.getLong("version")
				),
				seatId
		);
	}
	
	public HoldRow findHold(UUID holdId) {
		return jdbc.queryForObject(
				"""
				SELECT status, expires_at, ended_at
				FROM seat_reservation.seat_holds
				WHERE hold_id = ?
				""",
				(rs, rowNum) -> new HoldRow(
						rs.getString("status"),
						rs.getObject("expires_at", LocalDateTime.class),
						rs.getObject("ended_at", LocalDateTime.class)
				),
				holdId
		);
	}
	
	public PaymentRow findPayment(UUID paymentAttemptId) {
		return jdbc.queryForObject(
				"""
				SELECT status, amount, resolved_at, failure_reason, external_reference
				FROM seat_reservation.payment_attempts
				WHERE payment_attempt_id = ?
				""",
				(rs, rowNum) -> new PaymentRow(
						rs.getString("status"),
						rs.getLong("amount"),
						rs.getObject("resolved_at", LocalDateTime.class),
						rs.getString("failure_reason"),
						rs.getString("external_reference")
				),
				paymentAttemptId
		);
	}
	
	public UUID findCurrentReservationId(long seatId) {
		return jdbc.queryForObject(
				"""
				SELECT current_reservation_id FROM seat_reservation.session_seats WHERE seat_id = ?
				""", UUID.class, seatId
		);
	}
	
	public long countPaymentAttempts(UUID holdId) {
		return jdbc.queryForObject(
				"""
				SELECT count(*) FROM seat_reservation.payment_attempts WHERE hold_id = ?
				""", Long.class, holdId
		);
	}
	
	public List<ReservationRow> findReservations(long seatId){
		return jdbc.query(
				"""
				SELECT
						reservation_id,
						user_id,
						payment_attempt_id,
						seat_number_snapshot,
						grade_snapshot,
						price_snapshot,
						status,
						confirmed_at
				FROM
						seat_reservation.reservations
				WHERE seat_id = ?
				""",
				(rs, rowNum) -> new ReservationRow(
						rs.getObject("reservation_id", UUID.class),
						rs.getObject("user_id", UUID.class),
						rs.getObject("payment_attempt_id", UUID.class),
						rs.getInt("seat_number_snapshot"),
						rs.getString("grade_snapshot"),
						rs.getLong("price_snapshot"),
						rs.getString("status"),
						rs.getObject("confirmed_at", LocalDateTime.class)
				),
				seatId
		);
	}
	
	public ReservationStateRow findReservationState(UUID reservationId) {
		return jdbc.queryForObject(
				"""
				SELECT status, cancelled_at
				FROM seat_reservation.reservations
				WHERE reservation_id = ?
				""",
				(rs, rowNum) -> new ReservationStateRow(
						rs.getString("status"),
						rs.getObject("cancelled_at", LocalDateTime.class)
				),
				reservationId
		);
	}
	
	// 좌석에 CONFIRMED 예약을 바로 만든다 (점유 COMPLETED → 결제 SUCCEEDED → 예약)
	// 확정 시각을 임의로 정해야 하는 조회 테스트용
	public UUID createReservation(long seatId, UUID userId, LocalDateTime confirmedAt) {
		UUID holdId = UUID.randomUUID();
		UUID attemptId = UUID.randomUUID();
		UUID reservationId = UUID.randomUUID();
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.seat_holds (hold_id, seat_id, user_id, status, held_at, expires_at, ended_at)
				VALUES (?, ?, ?, 'COMPLETED', ?, ?, ?)
				""",
				holdId, seatId, userId,
				confirmedAt.minusMinutes(1),
				confirmedAt.plusMinutes(4),
				confirmedAt
		);
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.payment_attempts (payment_attempt_id, hold_id, amount, status, requested_at, resolved_at)
				VALUES (?, ?, 10000, 'SUCCEEDED', ?, ?)
				""",
				attemptId,
				holdId,
				confirmedAt,
				confirmedAt
		);
		
		jdbc.update(
				"""
				INSERT INTO seat_reservation.reservations(
					reservation_id,
					seat_id,
					user_id,
					payment_attempt_id,
				  seat_number_snapshot,
				  grade_snapshot,
				  price_snapshot,
				  status,
				  confirmed_at
				)
				VALUES (?, ?, ?, ?, 1, 'VIP', 10000, 'CONFIRMED', ?)
				""",
				reservationId, seatId, userId, attemptId, confirmedAt
		);
		
		return reservationId;
	}
	
	private static long newId() {
		return ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
	}
}
