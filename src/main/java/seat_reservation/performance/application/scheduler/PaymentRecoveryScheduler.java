package seat_reservation.performance.application.scheduler;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.properties.PaymentRecoveryProperties;
import seat_reservation.performance.application.service.PaymentService;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;
import seat_reservation.performance.application.transfer.PaymentResponseStatus;
import seat_reservation.performance.domain.model.PaymentResponse;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentRecoveryScheduler {

	private final PaymentService paymentService;
	
	private final PaymentGateway paymentGateway;
	
	private final PaymentRecoveryProperties recoveryProperties;
	
	private final Clock clock;
	
	public void recoverScheduling() {
		LocalDateTime threshold = LocalDateTime.now(clock).minus(recoveryProperties.gracePeriod());
		
		// 1. 복구 대상 조회
		List<UUID> targets = paymentService.findRecoveryTargetIds(threshold, recoveryProperties.batchSize());
		
		if (!targets.isEmpty()) {
			log.info(
					"[PaymentRecoveryScheduler]: targetSize={}",
					targets.size()
			);
		}
		
		// 2. 한 건씩 복구. 한 건이 실패해도 나머지는 계속 진행
		int resolvedCount = 0;
		
		for (UUID attemptId : targets) {
			try {
				if (recover(attemptId)) {
					resolvedCount++;
				}
			}
			
			catch (RuntimeException e) {
				log.error(
						"[PaymentRecoveryScheduler]: attemptId={}",
						attemptId,
						e
				);
			}
		}
		
		if (resolvedCount > 0) {
			log.info(
					"[PaymentRecoveryScheduler]: 결제 결과를 확정했습니다. resolvedCount={}",
					resolvedCount
			);
		}
	}
	
	public boolean recover(UUID attemptId) {
		PaymentGatewayResult result = paymentGateway.inquire(attemptId.toString());
		
		PaymentResponse response = paymentService.completePayment(attemptId, result);
		
		return response.status() != PaymentResponseStatus.PROCESSING;
	}
}
