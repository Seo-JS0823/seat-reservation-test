package seat_reservation.performance.infrastructure.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VirtualThreadConfig {
	
	@Bean(name = "pgExecutor", destroyMethod = "close")
	public ExecutorService pgExecutor() {
		return Executors.newVirtualThreadPerTaskExecutor();
	}
}
