package seat_reservation.performance.application.scheduler;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import lombok.RequiredArgsConstructor;
import seat_reservation.performance.application.properties.PaymentRecoveryProperties;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
		name = "seat.scheduling.enabled",
		havingValue = "true",
		matchIfMissing = true
)
@RequiredArgsConstructor
public class PaymentRecoverySchedulingConfig implements SchedulingConfigurer {

	private final PaymentRecoveryScheduler paymentRecoveryScheduler;
	
	private final PaymentRecoveryProperties recoveryProperties;

	@Override
	public void configureTasks(ScheduledTaskRegistrar taskRegistrar) {
		taskRegistrar.addFixedDelayTask(
				paymentRecoveryScheduler::recoverScheduling,
				recoveryProperties.interval()
		);
	}
}
