DROP INDEX seat_reservation.uk_payment_attempts_live_hold;

CREATE UNIQUE INDEX uk_payment_attempts_live_hold
  ON seat_reservation.payment_attempts (hold_id)
  WHERE status IN ('PENDING', 'UNKNOWN', 'SUCCEEDED', 'MANUAL_REVIEW');