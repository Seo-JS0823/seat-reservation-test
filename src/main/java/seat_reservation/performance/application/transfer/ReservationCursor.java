package seat_reservation.performance.application.transfer;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.CommonError;
import seat_reservation.performance.domain.model.Reservation;

/**
 * 목록의 마지막으로 본 위치 = 정렬 키 (confirmedAt, reservationId)
 * 클라이언트에는 내용을 알 필요 없는 문자열(Base64)로 준다.
 */
public record ReservationCursor(LocalDateTime confirmedAt, UUID reservationId) {

	private static final String DELIMITER = "|";
	
	public static ReservationCursor of(Reservation reservation) {
		return new ReservationCursor(
				reservation.getConfirmedAt(),
				reservation.getReservationId()
		);
	}
	
	public String encode() {
		String raw = confirmedAt + DELIMITER + reservationId;
		
		return Base64.getUrlEncoder()
				.withoutPadding()
				.encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}
	
	public static ReservationCursor decode(String cursor) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\|", -1);
			
			if (parts.length != 2) {
				throw new IllegalArgumentException("cursor parts=" + parts.length);
			}
			
			return new ReservationCursor(LocalDateTime.parse(parts[0]), UUID.fromString(parts[1]));
		}
		
		catch (IllegalArgumentException | DateTimeException e) {
			throw new BusinessException(CommonError.BAD_REQUEST, e);
		}
	}
}
