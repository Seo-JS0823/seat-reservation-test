CREATE TABLE seat_reservation.payment_attempts (
  payment_attempt_id UUID NOT NULL,
  hold_id UUID NOT NULL,
  amount BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL,
  requested_at TIMESTAMP NOT NULL,
  resolved_at TIMESTAMP,
  failure_reason VARCHAR(255),
  external_reference VARCHAR(255),
  
  CONSTRAINT pk_payment_attempts PRIMARY KEY (payment_attempt_id),
  CONSTRAINT fk_payment_attempts_seat_hold
    FOREIGN KEY (hold_id) REFERENCES seat_reservation.seat_holds (hold_id)
);

CREATE UNIQUE INDEX uk_payment_attempts_live_hold
  ON seat_reservation.payment_attempts (hold_id)
  WHERE status IN ('PENDING', 'UNKNOWN', 'SUCCEEDED');