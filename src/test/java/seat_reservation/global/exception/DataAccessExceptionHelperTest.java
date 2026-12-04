package seat_reservation.global.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;

public class DataAccessExceptionHelperTest {

	private static final String KOREAN_UNIQUE_MESSAGE =
			"오류: 중복된 키 값이 \"uk_seat_holds_live_seat\" 고유 제약 조건을 위반함";

	@Test
	@DisplayName("한국어 메시지여도 제약 이름 필드로 활성 점유 충돌을 판별한다")
	void koreanMessage_liveSeatHold() {
		DataIntegrityViolationException e = wrap(psql("23505", "uk_seat_holds_live_seat", KOREAN_UNIQUE_MESSAGE));

		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX))
				.isTrue();
	}

	@Test
	@DisplayName("다른 유니크 제약 위반은 활성 점유 충돌로 보지 않는다")
	void otherUniqueConstraint() {
		DataIntegrityViolationException e = wrap(psql("23505", "uk_session_seat_session_number", "duplicate key"));

		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX))
				.isFalse();
	}

	@Test
	@DisplayName("제약 이름이 같아도 유니크 위반(23505)이 아니면 false")
	void notUniqueViolation() {
		DataIntegrityViolationException e = wrap(psql("23502", "uk_seat_holds_live_seat", "null value"));

		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX))
				.isFalse();
	}

	@Test
	@DisplayName("결제 시도 인덱스 충돌은 결제 시도 제약으로만 판별된다")
	void livePaymentAttempt() {
		DataIntegrityViolationException e = wrap(psql("23505", "uk_payment_attempts_live_hold", "중복된 키 값"));

		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_PAYMENT_ATTEMPT))
				.isTrue();
		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX))
				.isFalse();
	}

	@Test
	@DisplayName("cause 체인에 PSQLException이 없으면 false")
	void noPsqlException() {
		DataIntegrityViolationException e =
				new DataIntegrityViolationException("x", new SQLException("other driver", "23505"));

		assertThat(DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX))
				.isFalse();
	}

	// 서버 오류 필드: 한 글자 코드 + 값, \0으로 구분 (C=SQLState, n=제약 이름, M=메시지)
	private static PSQLException psql(String sqlState, String constraint, String message) {
		return new PSQLException(new ServerErrorMessage(
				"SERROR\0C" + sqlState + "\0M" + message + "\0n" + constraint + "\0"));
	}

	// 운영 로그와 같은 체인: DIVE -> Hibernate CVE(제약 이름 null) -> PSQLException
	private static DataIntegrityViolationException wrap(PSQLException psql) {
		return new DataIntegrityViolationException(
				"could not execute statement",
				new ConstraintViolationException("could not execute statement", psql, null));
	}
}