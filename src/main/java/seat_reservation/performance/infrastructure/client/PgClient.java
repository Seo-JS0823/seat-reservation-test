package seat_reservation.performance.infrastructure.client;

import java.net.http.HttpClient;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import lombok.extern.slf4j.Slf4j;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.properties.PgProperties;
import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;

@Slf4j
@Component
public class PgClient implements PaymentGateway {
	
	private final RestClient rc;
	private final ExecutorService executor;
	
	public PgClient(RestClient.Builder builder, PgProperties props, @Qualifier("pgExecutor") ExecutorService executor) {
		HttpClient httpClient = HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(props.connectTimeout())
				.build();
		
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(props.readTimeout());
		
		this.rc = builder
				.baseUrl(props.baseUrl())
				.requestFactory(factory)
				.build();
		
		this.executor = executor;
	}
	
	@Override
	public CompletableFuture<PaymentGatewayResult> confirm(PaymentConfirmCommand command) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				PaymentConfirmResponse response = rc.post()
						.uri("/v1/payments/confirm")
						.body(command)
						.retrieve()
						.body(PaymentConfirmResponse.class);
				
				return toResult(command.orderId(), response);
			}
			// 4xx
			catch (HttpClientErrorException e) {
				return PaymentGatewayResult.failed(e.getStatusCode().toString());
			}
			// 5xx
			catch (HttpServerErrorException e) {
				log.warn(
						"[PG] 5xx orderId={} status={}",
						command.orderId(),
						e.getStatusCode()
				);
				return PaymentGatewayResult.unknown();
			}
			// 타임아웃,연결 끊김 등 I/O 문제
			catch (ResourceAccessException e) {
				log.warn(
						"[PG] I/O error orderId={}",
						command.orderId(),
						e
				);
				return PaymentGatewayResult.unknown();
			}
			// 응답 파싱 실패 등
			catch (RestClientException e) {
				log.warn(
						"[PG] unexpected response orderId={}",
						command.orderId(),
						e
				);
				return PaymentGatewayResult.unknown();
			}
		}, executor);
	}

	@Override
	public CompletableFuture<PaymentGatewayResult> inquire(String orderId) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				PaymentConfirmResponse response = rc.get()
						.uri("/v1/payments/orders/{orderId}", orderId)
						.retrieve()
						.body(PaymentConfirmResponse.class);
				
				return toResult(orderId, response);
			}
			catch (HttpClientErrorException.NotFound e) {
				log.info(
						"[PG] inquire not found orderId={}",
						orderId
				);
				
				return PaymentGatewayResult.failed("PG_ORDER_NOT_FOUND");
			}
			catch (HttpClientErrorException e) {
				log.warn(
						"[PG] inquire rejected orderId={} status={}",
						orderId,
						e.getStatusCode()
				);
				
				return PaymentGatewayResult.unknown();
			}
			
			catch (RestClientException e) {
				log.warn(
						"[PG] inquire failed orderId={}",
						orderId,
						e
				);
				
				return PaymentGatewayResult.unknown();
			}
			
			
		}, executor);
	}
	
	private PaymentGatewayResult toResult(String orderId, PaymentConfirmResponse response) {
		if (response == null || response.status() == null) {
			log.warn(
					"[PG} empty or invalid response orderId={} response={}",
					orderId, response
			);
			
			return PaymentGatewayResult.unknown();
		}
		
		return switch (response.status()) {
			case "APPROVED" -> {
				// 승인인데 결제 결과 응답에 금액이 없으면 검증할 수 없음
				// 깨진 응답으로 보고 UNKNOWN 처리
				if (response.amount() == null) {
					log.warn(
							"[PG] approved without amount orderId={}",
							orderId
					);
					yield PaymentGatewayResult.unknown();
				}
				yield PaymentGatewayResult.succeeded(response.paymentKey(), response.amount());
			}
			case "DECLINED" -> PaymentGatewayResult.failed(response.failureCode());
			default -> {
				log.warn(
						"[PG] unknown status orderId={} status={}",
						orderId, response.status()
				);
				yield PaymentGatewayResult.unknown();
			}
		};
	}

}
