package seat_reservation.performance.domain.repository;

import seat_reservation.performance.domain.model.PaymentAttempt;

public interface PaymentRepository {

	PaymentAttempt save(PaymentAttempt paymentAttempt);
}
