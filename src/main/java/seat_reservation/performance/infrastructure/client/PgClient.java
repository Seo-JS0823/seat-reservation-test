package seat_reservation.performance.infrastructure.client;

import java.net.http.HttpClient;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.performance.application.port.PaymentGateway;
import seat_reservation.performance.application.properties.PgProperties;
import seat_reservation.performance.application.transfer.PaymentCommands.PaymentConfirmCommand;
import seat_reservation.performance.application.transfer.PaymentGatewayResult;

@Slf4j
@Component
@RequiredArgsConstructor
public class PgClient implements PaymentGateway {
	
	private final RestClient rc;
	
	public PgClient(RestClient.Builder builder, PgProperties props) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(props.connectTimeout())
				.build();
		
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(props.readTimeout());
		
		this.rc = builder
				.baseUrl(props.baseUrl())
				.requestFactory(factory)
				.build();
	}
	
	@Override
	public PaymentGatewayResult confirm(PaymentConfirmCommand command) {
		try {
			PaymentConfirmResponse response = rc.post()
					.uri("/v1/payments/confirm")
					.body(command)
					.retrieve()
					.body(PaymentConfirmResponse.class);
			
			return switch (response.status()) {
				case "APPROVED" -> PaymentGatewayResult.succeeded(response.paymentKey());
				case "DECLINED" -> PaymentGatewayResult.failed(response.failureCode());
				default -> PaymentGatewayResult.unknown();
			};
		}
		
		// 4xx
		catch (HttpClientErrorException e) {
			return PaymentGatewayResult.failed(e.getStatusCode().toString());
		}
		
		// 5xx
		catch (HttpServerErrorException e) {
			return PaymentGatewayResult.unknown();
		}
		
		// 타임아웃, 연결 끊김 등 I/O 문제
		catch (ResourceAccessException e) {
			return PaymentGatewayResult.unknown();
		}
		
		// 응답 파싱 실패 등
		catch (RestClientException e) {
			return PaymentGatewayResult.unknown();
		}
	}

}
