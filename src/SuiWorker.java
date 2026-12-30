package in.imouto.applistcompat;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class SuiWorker {
	// A blocked Binder call can outlive its timeout. Skip Sui while busy.
	private static final ThreadPoolExecutor WORKER =
		new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS, new SynchronousQueue<>(), task -> {
			Thread thread = new Thread(task, "AppListCompat-Sui");
			thread.setDaemon(true);
			return thread;
		});

	static <T> T call(Callable<T> query) {
		FutureTask<T> task = new FutureTask<>(query);
		try {
			WORKER.execute(task);
			return task.get(300, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException | TimeoutException | RejectedExecutionException e) {
			// The provider will try its next backend.
		}
		task.cancel(false);
		return null;
	}
}
