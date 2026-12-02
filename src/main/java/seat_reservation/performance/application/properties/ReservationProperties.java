package seat_reservation.performance.application.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 
 */
@ConfigurationProperties(prefix = "reservation")
public record ReservationProperties(
		Duration cancelDeadline
) {

	public ReservationProperties  {
		if (cancelDeadline == null || cancelDeadline.isNegative()) {
			throw new IllegalStateException(
					"[ReservationProperties]: reservation.cancel-deadline: 취소 제한시간은 0 이상으로 설정해주세요."
			);
		}
	}
	
}
