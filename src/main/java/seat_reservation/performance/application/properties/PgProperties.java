package seat_reservation.performance.application.properties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "payment.pg")
public record PgProperties(
		String baseUrl,
		Duration connectTimeout,
		Duration readTimeout
) {
	private static final String ERROR_PREFIX_FORMATTED = "[PgProperties]: payment.pg.%s: %s";
	
	public PgProperties {
		List<String> errors = new ArrayList<>();
		
		if (baseUrl == null || baseUrl.isBlank())
			errors.add(ERROR_PREFIX_FORMATTED.formatted(
					"baseUrl",
					"외부 PG 연동 경로를 설정해주세요."
			));
		
		if (connectTimeout == null || connectTimeout.isNegative() || connectTimeout.isZero())
			errors.add(ERROR_PREFIX_FORMATTED.formatted(
					"connect-timeout",
					"연결 타임아웃을 설정해주세요."
			));
		
		if (readTimeout == null || readTimeout.isNegative() || readTimeout.isZero())
			errors.add(ERROR_PREFIX_FORMATTED.formatted(
					"read-timeout",
					"응답 타임아웃을 설정해주세요."
			));
		
		
		
		if (!errors.isEmpty()) {
			throw new IllegalStateException("PG 연결 설정 검증 실패:\n" + String.join("\n", errors));
		}
	}
}
