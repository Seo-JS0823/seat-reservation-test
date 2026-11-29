package seat_reservation.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import seat_reservation.support.SeatTestData;

/*
 * 테스트 클래스마다 @SpringBootTest 속성과 @Import 속성을 따로 쓰면
 * 하나만 빼먹어도 잘못된 DB에 연결되거나 스케줄러가 켜진 채로 돌 수 있다.
 * 
 * 공통 애노테이션 설정으로 묶어서 실수를 방지한다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
		"seat.scheduling.enabled=false",
		
		// junit-platform.properties의 parallelism 4 * 테스트 하나의 최대 동시 연결 3 = 12, 여유 4
		"spring.datasource.hikari.maximum-pool-size=16",
		
		// 연결을 못 받으면 Outcome의 대기보다 먼저 실패해서 원인이 결과 라벨에 남는다
		"spring.datasource.hikari.connection-timeout=3000"
})
@Import({
	SeatReservationTestcontainersConfig.class,
	TestClock.class,
	SeatTestData.class,
})
public @interface IntegrationTest {

}
