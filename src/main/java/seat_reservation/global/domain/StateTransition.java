package seat_reservation.global.domain;

import java.util.Set;

/**
 * 상태 전이 규칙 공통 틀
 */
public interface StateTransition<S extends Enum<S> & StateTransition<S>> {

	Set<S> allowedNextStatuses();
	
	RuntimeException invalidTransitionException();
	
	default boolean canTransitionTo(S nextStatus) {
		return nextStatus != null && allowedNextStatuses().contains(nextStatus);
	}
	
	default S transitionTo(S nextStatus) {
		if (!canTransitionTo(nextStatus)) {
			throw invalidTransitionException();
		}
		return nextStatus;
	}
	
	default boolean isTerminal() {
		return allowedNextStatuses().isEmpty();
	}
}
