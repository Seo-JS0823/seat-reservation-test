package seat_reservation.support;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 작업들을 출발선에 세웠다가 go() 한 번에 같이 출발시킨다.
 */
public class StartLine implements AutoCloseable {

	private final CountDownLatch start = new CountDownLatch(1);
	
	private final ExecutorService pool = Executors.newCachedThreadPool();
	
	/**
	 * 작업을 출발선에 세우고 go()가 불릴 때까지 기다렸다가 실행된다.
	 */
	public <T> Future<T> submit(Callable<T> task) {
		return pool.submit(() -> {
			start.await();
			return task.call();
		});
	}
	
	public void go() {
		start.countDown();
	}
	
	@Override
	public void close() throws Exception {
		pool.shutdown();
	}

}
