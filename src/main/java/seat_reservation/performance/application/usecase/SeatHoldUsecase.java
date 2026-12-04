package seat_reservation.performance.application.usecase;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import seat_reservation.global.exception.DataAccessExceptionHelper;
import seat_reservation.performance.application.logger.LoggerMessages;
import seat_reservation.performance.application.service.SessionSeatService;
import seat_reservation.performance.application.transfer.SessionSeatHold;
import seat_reservation.performance.domain.exception.SeatError;
import seat_reservation.performance.domain.exception.SeatException;

@Slf4j
@Service
@RequiredArgsConstructor
public class SeatHoldUsecase {

	private final SessionSeatService seatService;
	
	private final Clock clock;
	
	public SessionSeatHold seatHold(Long seatId, UUID userId) {
		UUID holdId = UUID.randomUUID();
		LocalDateTime now = LocalDateTime.now(clock);
		
		try {
			return seatService.seatHold(seatId, userId, holdId, now);
		}
		// 낙관적 락 충돌 -> SeatException 변환
		catch (OptimisticLockingFailureException e) {
			log.debug(
					"[SeatHoldUsecase]: seatHold: type={} seatId={}, holdId={}",
					LoggerMessages.OPTIMISTIC_LOCK,
					seatId,
					holdId
			);
			
			throw new SeatException(SeatError.SEAT_HOLD_NOT_STATUS, e);
		}
		// 비관적 락 실패 -> SeatException 변환
		catch (PessimisticLockingFailureException e) {
			log.warn(
					"[SeatHoldUsecase]: seatHold: type={} seatId={}, holdId={}, cause={}",
					LoggerMessages.PESSIMISTIC_LOCK,
					seatId,
					holdId,
					e.getMostSpecificCause().getMessage()
			);
			
			throw new SeatException(SeatError.SEAT_HOLD_NOT_STATUS, e);
		}
		// 부분 유니크 제약 조건 충돌 -> SeatException 변환
		catch (DataIntegrityViolationException e) {
			if (DataAccessExceptionHelper.isUniqueViolation(e, DataAccessExceptionHelper.LIVE_HOLD_INDEX)) {
				log.debug(
						"[SeatHoldUsecase]: seatHold: type={} seatId={}, holdId={}",
						LoggerMessages.UNIQUE,
						seatId,
						holdId
				);
				
				throw new SeatException(SeatError.SEAT_HOLD_NOT_STATUS, e);
			}
			
			throw e;
		}
	}

	public void cancelSeatHold(Long seatId, UUID userId, UUID holdId) {
		LocalDateTime now = LocalDateTime.now(clock);
		
		try {
			seatService.seatCancel(seatId, userId, holdId, now);
		} catch (OptimisticLockingFailureException e) {
			log.debug(
					"[SeatHoldUsecase]: cancelSeatHold: type={} seatId={}, holdId={}",
					LoggerMessages.OPTIMISTIC_LOCK,
					seatId,
					holdId
			);
			
			throw new SeatException(SeatError.SEAT_HOLD_INVALID_STATE, e);
		} catch (PessimisticLockingFailureException e) {
			log.warn(
					"[SeatHoldUsecase]: cancelSeatHold: type={} seatId={}, holdId={}, cause={}",
					LoggerMessages.PESSIMISTIC_LOCK,
					seatId,
					holdId,
					e.getMostSpecificCause().getMessage()
			);
			
			throw new SeatException(SeatError.SEAT_HOLD_INVALID_STATE, e);
		}
	}
}
