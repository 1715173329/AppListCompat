package in.imouto.applistcompat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SuiWorkerTest {
	public static void main(String[] args) throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch finished = new CountDownLatch(1);
		AtomicBoolean stale = new AtomicBoolean();

		long start = System.nanoTime();
		assert SuiWorker.call(() -> {
			release.await(3, TimeUnit.SECONDS);
			finished.countDown();
			return "late";
		}) == null;
		assert TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1500;
		start = System.nanoTime();
		assert SuiWorker.call(() -> stale.compareAndSet(false, true)) == null;
		assert TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 200;
		release.countDown();
		assert finished.await(1, TimeUnit.SECONDS);
		// The latch fires just before the worker becomes idle.
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
		while (!"fresh".equals(SuiWorker.call(() -> "fresh"))) {
			assert System.nanoTime() < deadline;
			Thread.sleep(5);
		}
		assert !stale.get();
		assert SuiWorker.call(() -> { throw new IllegalStateException(); }) == null;
		System.out.println("Sui failure, timeout, stale work and recovery passed");
	}
}
