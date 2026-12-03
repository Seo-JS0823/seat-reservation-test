package seat_reservation.performance.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import seat_reservation.global.exception.BusinessException;
import seat_reservation.global.exception.CommonError;
import seat_reservation.performance.application.service.ReservationReader;
import seat_reservation.performance.application.service.ReservationService;
import seat_reservation.performance.application.transfer.CursorPage;

@WebMvcTest(ReservationAPI.class)
public class ReservationAPITest {

	@Autowired
	private MockMvcTester mvc;
	
	@MockitoBean
	private ReservationReader reservationReader;
	
	@MockitoBean
	private ReservationService reservationService;
	
	private final UUID userId = UUID.randomUUID();
	
	@Test
	@DisplayName("cursor, size 없이 요청 → 첫 페이지, 기본 size 20")
	void defaults() {
		given(reservationReader.getMyReservations(userId, null, 20))
				.willReturn(new CursorPage<>(List.of(), null, false));
		
		assertThat(mvc.get().uri("/api/v1/reservations").header("X-User-Id", userId))
				.hasStatusOk()
				.bodyJson()
				.extractingPath("$.hasNext").isEqualTo(false);
		
		then(reservationReader).should().getMyReservations(userId, null, 20);
	}
	
	@Test
	@DisplayName("잘못된 커서 → 400, code = INVALID_CURSOR")
	void invalidCursor_400() {
		given(reservationReader.getMyReservations(userId, "broken", 20))
				.willThrow(new BusinessException(CommonError.BAD_REQUEST));
		
		assertThat(mvc.get().uri("/api/v1/reservations?cursor=broken").header("X-User-Id", userId))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("BAD_REQUEST");
	}
	
	@Test
	@DisplayName("X-User-Id 헤더 없음 → 400")
	void missingHeader_400() {
		assertThat(mvc.get().uri("/api/v1/reservations"))
				.hasStatus(HttpStatus.BAD_REQUEST);
		
		then(reservationReader).shouldHaveNoInteractions();
	}
}