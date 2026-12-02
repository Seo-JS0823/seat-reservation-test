package seat_reservation.performance.application.properties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "payment.recovery")
public record PaymentRecoveryProperties(
		Duration interval,
		Duration gracePeriod,
		Integer batchSize,
		Duration giveUpAfter
) {
	
	private static final String ERROR_PERFIX_FORMATTED = "[PaymentRecoveryProperties]: payment.recovery.%s: %s";
	
	public PaymentRecoveryProperties {
		List<String> errors = new ArrayList<>();
		
		if (interval == null || interval.isNegative() || interval.isZero()) {
			errors.add(ERROR_PERFIX_FORMATTED.formatted(
					"interval",
					"복구 스케줄링 실행 간격을 설정해주세요."
			));
		}
		
		if (gracePeriod == null || gracePeriod.isNegative() || gracePeriod.isZero()) {
			errors.add(ERROR_PERFIX_FORMATTED.formatted(
					"grace-period",
					"복구 대기 시간을 설정해주세요."
			));
		}
		
		if (batchSize == null || batchSize <= 0) {
			errors.add(ERROR_PERFIX_FORMATTED.formatted(
					"batch-size",
					"복구 처리 사이즈는 1 이상이어야 합니다."
			));
		}
		
		if (giveUpAfter == null || giveUpAfter.isNegative() || giveUpAfter.isZero()) {
			errors.add(ERROR_PERFIX_FORMATTED.formatted(
					"give-up-after",
					"자동 복구 포기 시간을 설정해주세요."
			));
		}
		
		else if (gracePeriod != null && giveUpAfter.compareTo(gracePeriod) <= 0) {
			errors.add(ERROR_PERFIX_FORMATTED.formatted(
					"give-up-after",
					"grace-period 보다 길어야 합니다."
			));
		}
		
		if (!errors.isEmpty()) {
			throw new IllegalStateException("결제 복구 설정 검증 실패:\n" + String.join("\n", errors));
		}
	}
}
