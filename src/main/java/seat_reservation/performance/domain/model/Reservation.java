package seat_reservation.performance.domain.model;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import seat_reservation.performance.domain.exception.PaymentError;
import seat_reservation.performance.domain.exception.PaymentException;
import seat_reservation.performance.domain.exception.ReservationError;
import seat_reservation.performance.domain.exception.ReservationException;

@Entity
@Table(name = "reservations")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Reservation {

	@Id
	private UUID reservationId;
	
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "seat_id", nullable = false, updatable = false)
	private SessionSeat seat;
	
	@Column(nullable = false, updatable = false)
	private UUID userId;
	
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "payment_attempt_id", nullable = false, updatable = false)
	private PaymentAttempt attempt;
	
	@Column(nullable = false, updatable = false)
	private Integer seatNumberSnapshot;
	
	@Column(nullable = false, updatable = false, length = 20)
	@Enumerated(EnumType.STRING)
	private SeatGrade gradeSnapshot;
	
	@Column(nullable = false, updatable = false)
	private Long priceSnapshot;
	
	@Column(nullable = false, length = 20)
	@Enumerated(EnumType.STRING)
	private ReservationStatus status;
	
	@Column(nullable = false, updatable = false)
	private LocalDateTime confirmedAt;
	
	@Column
	private LocalDateTime cancelledAt;
	
	/**
	 * 성공한 결제 시도로만 예약을 만든다.
	 * 
	 * 예약자 = 결제한 점유의 주인
	 * 좌석   = 점유한 좌석
	 */
	public static Reservation confirm(UUID reservationId, PaymentAttempt attempt, LocalDateTime confirmedAt) {
		if (reservationId == null || attempt == null || confirmedAt == null) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_CONFIRM);
		}
		
		if (attempt.getStatus() != PaymentStatus.SUCCEEDED) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_CONFIRM);
		}
		
		SessionSeat seat = attempt.getSeat();
		
		Reservation reservation = new Reservation();
		
		reservation.reservationId = reservationId;
		reservation.seat = seat;
		reservation.userId= attempt.getHold().getUserId();
		reservation.attempt = attempt;
		reservation.seatNumberSnapshot = seat.getSeatNumber();
		reservation.gradeSnapshot = seat.getGrade();
		reservation.priceSnapshot = seat.getPrice();
		reservation.status = ReservationStatus.CONFIRMED;
		reservation.confirmedAt = confirmedAt;
		
		return reservation;
	}
	
	public boolean cancel(LocalDateTime now, Duration cancelDeadline) {
		if (this.status == ReservationStatus.CANCELLED) {
			return false;
		}
		
		if (now == null || cancelDeadline == null) {
			throw new ReservationException(ReservationError.INVALID_RESERVATION_STATE);
		}
		
		LocalDateTime cancelableUntil = this.seat.getSession().getStartAt().minus(cancelDeadline);
		
		if (!now.isBefore(cancelableUntil)) {
			throw new ReservationException(ReservationError.RESERVATION_CANCEL_DEADLINE_PASSED);
		}
		
		this.status = this.status.transitionTo(ReservationStatus.CANCELLED);
		this.cancelledAt = now;
		this.seat.cancelReservation(this.reservationId);
		
		return true;
	}
	
	public boolean isOwnerBy(UUID userId) {
		return userId != null && userId.equals(this.userId);
	}
}
