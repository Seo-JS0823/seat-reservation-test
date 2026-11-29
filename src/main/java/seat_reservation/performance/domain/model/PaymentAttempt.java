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
@Table(name = "payment_attempt")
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
}
