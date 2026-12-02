package seat_reservation.performance.domain.model;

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

@Entity
@Table(name = "payment_attempts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class PaymentAttempt {

	@Id
	private UUID paymentAttemptId;
	
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "hold_id", nullable = false, updatable = false)
	private SeatHold hold;
	
	@Column(nullable = false, updatable = false)
	private Long amount;
	
	@Column(nullable = false, length = 20)
	@Enumerated(EnumType.STRING)
	private PaymentStatus status;
	
	@Column(nullable = false, updatable = false)
	private LocalDateTime requestedAt;
	
	@Column
	private LocalDateTime resolvedAt;
	
	@Column
	private String failureReason;
	
	@Column
	private String externalReference;
	
	public static PaymentAttempt start(UUID paymentAttemptId, SeatHold hold, Long amount, LocalDateTime requestedAt) {
		if (amount == null || amount <= 0) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_START);
		}
		
		if (paymentAttemptId == null || hold == null || requestedAt == null) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_START);
		}
		
		PaymentAttempt paymentAttempt = new PaymentAttempt();
		
		paymentAttempt.paymentAttemptId = paymentAttemptId;
		paymentAttempt.amount = amount;
		paymentAttempt.hold = hold;
		paymentAttempt.requestedAt = requestedAt;
		paymentAttempt.status = PaymentStatus.PENDING;
		
		return paymentAttempt;
	}
	
	/**
	 * @return SUCCEEDED가 되었으면 true
	 *         (성공했거나 금액 불일치로 MANUAL_REVIEW가 되면 false → 예약을 만들지 않음) 
	 */
	public boolean success(String paymentKey, Long approvedAmount, UUID reservationId, LocalDateTime resolvedAt) {
		if (this.status == PaymentStatus.SUCCEEDED) {
			return false;
		}
		
		if (paymentKey == null || paymentKey.isBlank()) {
			throw new PaymentException(PaymentError.INVALID_PAYMENT_CONFIRM);
		}
		
		// 승인 금액이 요청 금액과 다르면 확정하지 않음
		// 돈은 빠졌을 수 있으므로 좌석은 유지하고 수동 확인 상태로 넘긴다
		if (!this.amount.equals(approvedAmount)) {
			holdForReview(paymentKey, "AMOUNT_MISMATCH");
			return false;
		}
		
		this.status = this.status.transitionTo(PaymentStatus.SUCCEEDED);
		this.externalReference = paymentKey;
		this.resolvedAt = resolvedAt;
		this.hold.successPayment(reservationId, resolvedAt);
		return true;
	}

	public void failed(String failureCode, LocalDateTime resolvedAt) {
		if (this.status == PaymentStatus.FAILED) {
			return;
		}
		
		this.status = this.status.transitionTo(PaymentStatus.FAILED);
		this.failureReason = failureCode;
		this.resolvedAt = resolvedAt;
		this.hold.failPayment(resolvedAt);
	}

	/**
	 * 확정된 결과나 수동 확인 상태는 UNKNOWN으로 내리지 않음
	 * (예외 없이 무시)
	 */
	public void markUnknown() {
		if (this.status.canTransitionTo(PaymentStatus.UNKNOWN)) {
			this.status = PaymentStatus.UNKNOWN;
		}
	}
	
	/**
	 * UNKNOWN 상태에서만 가능한 MANUAL_REVIEW 상태 전환
	 */
	public boolean escalateIfOverdue(LocalDateTime cutoff) {
		if (this.status != PaymentStatus.UNKNOWN) {
			return false;
		}
		
		if (this.requestedAt.isAfter(cutoff)) {
			return false;
		}
		
		this.status = this.status.transitionTo(PaymentStatus.MANUAL_REVIEW);
		this.failureReason = "RECOVERY_TIMEOUT";
		return true;
	}
	
	public boolean isOwnerBy(UUID userId) {
		return userId != null && userId.equals(this.hold.getUserId());
	}
	
	public SessionSeat getSeat() {
		return this.hold.getSeat();
	}
	
	/**
	 * 수동 확인으로 넘기는데 좌석과 점유는 건드리지 않음
	 */
	private void holdForReview(String paymentKey, String reason) {
		if (this.status != PaymentStatus.MANUAL_REVIEW) {
			this.status = this.status.transitionTo(PaymentStatus.MANUAL_REVIEW);
		}
		
		this.externalReference = paymentKey;
		this.failureReason = reason;
	}
}
