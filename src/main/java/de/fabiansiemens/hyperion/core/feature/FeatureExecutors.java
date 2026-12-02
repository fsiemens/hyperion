package de.fabiansiemens.hyperion.core.feature;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * One bounded thread pool per feature, so that handlers do not run on the JDA event thread and a slow
 * feature cannot block the others. Size via {@code features.<id>.threads} / {@code features.<id>.queue},
 * defaults via {@code features.default.threads} (1) and {@code features.default.queue} (100).
 * With one thread, tasks of a feature run in order, as before.
 */
@Slf4j
@Service
public class FeatureExecutors {

	private final Environment environment;
	private final Map<String, ThreadPoolExecutor> executors = new ConcurrentHashMap<>();

	public FeatureExecutors(Environment environment) {
		this.environment = environment;
	}

	/**
	 * Runs the task in the pool of the feature.
	 * @param onRejected called on the calling thread if the pool's queue is full
	 */
	public void execute(String featureId, Runnable task, Runnable onRejected) {
		try {
			executorOf(featureId).execute(task);
		} catch(RejectedExecutionException e) {
			log.warn("Pool of feature '{}' is saturated, rejecting task", featureId);
			onRejected.run();
		}
	}

	private ThreadPoolExecutor executorOf(String featureId) {
		return executors.computeIfAbsent(featureId, id -> {
			int threads = property(id, "threads", 1);
			int queue = property(id, "queue", 100);
			log.info("Creating pool for feature '{}' ({} thread(s), queue {})", id, threads, queue);
			return new ThreadPoolExecutor(threads, threads, 60, TimeUnit.SECONDS,
					new ArrayBlockingQueue<>(queue), threadFactory(id));
		});
	}

	private int property(String featureId, String name, int fallback) {
		Integer defaultValue = environment.getProperty("features.default." + name, Integer.class, fallback);
		return Math.max(1, environment.getProperty("features." + featureId + "." + name, Integer.class, defaultValue));
	}

	private static ThreadFactory threadFactory(String featureId) {
		AtomicInteger counter = new AtomicInteger();
		return runnable -> {
			Thread thread = new Thread(runnable, "feature-" + featureId + "-" + counter.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		};
	}

	@PreDestroy
	void shutdown() {
		executors.values().forEach(ThreadPoolExecutor::shutdown);
	}
}
