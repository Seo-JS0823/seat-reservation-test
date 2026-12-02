CREATE TABLE seat_reservation.reservations (
  reservation_id UUID NOT NULL,
  seat_id BIGINT NOT NULL,
  user_id UUID NOT NULL,
  payment_attempt_id UUID NOT NULL,
  seat_number_snapshot INTEGER NOT NULL,
  grade_snapshot VARCHAR(20) NOT NULL,
  price_snapshot BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL,
  confirmed_at TIMESTAMP NOT NULL,
  cancelled_at TIMESTAMP,
  
  CONSTRAINT pk_reservations PRIMARY KEY (reservation_id),
  CONSTRAINT fk_reservations_session_seat
    FOREIGN KEY (seat_id) REFERENCES seat_reservation.session_seats (seat_id),
  CONSTRAINT fk_reservations_payment_attempt
    FOREIGN KEY (payment_attempt_id) REFERENCES seat_reservation.payment_attempts (payment_attempt_id),
  CONSTRAINT uk_reservation_payment_attempt UNIQUE (payment_attempt_id),
  CONSTRAINT ck_reservations_price CHECK (price_snapshot > 0)
);

CREATE UNIQUE INDEX uk_reservations_confirmed_seat
  ON seat_reservation.reservations (seat_id)
  WHERE status = 'CONFIRMED';