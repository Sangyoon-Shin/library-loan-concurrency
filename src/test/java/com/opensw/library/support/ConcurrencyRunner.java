package com.opensw.library.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

/**
 * 요청 N 개를 스레드 T 개로 "동시에 출발"시키고, 성공/실패 사유와 지연 시간을 모은다.
 * 각 작업은 성공 시 null, 실패 시 실패 사유 문자열을 돌려준다.
 */
public final class ConcurrencyRunner {

	private ConcurrencyRunner() {
	}

	public static Result run(int requests, int threads, IntFunction<String> task) throws InterruptedException {
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		AtomicInteger next = new AtomicInteger();
		AtomicInteger success = new AtomicInteger();
		Map<String, AtomicInteger> failures = new ConcurrentHashMap<>();
		List<Long> latencies = Collections.synchronizedList(new ArrayList<>());

		for (int t = 0; t < threads; t++) {
			executor.submit(() -> {
				ready.countDown();
				try {
					start.await();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}
				int i;
				while ((i = next.getAndIncrement()) < requests) {
					long begin = System.nanoTime();
					String failure;
					try {
						failure = task.apply(i);
					} catch (RuntimeException e) {
						failure = reason(e);
					}
					latencies.add(System.nanoTime() - begin);
					if (failure == null) {
						success.incrementAndGet();
					} else {
						failures.computeIfAbsent(failure, key -> new AtomicInteger()).incrementAndGet();
					}
				}
			});
		}
		ready.await();
		long begin = System.nanoTime();
		start.countDown();
		executor.shutdown();
		if (!executor.awaitTermination(5, TimeUnit.MINUTES)) {
			executor.shutdownNow();
			throw new IllegalStateException("concurrency run timed out");
		}
		long elapsed = System.nanoTime() - begin;

		Map<String, Integer> failureCounts = new TreeMap<>();
		failures.forEach((key, value) -> failureCounts.put(key, value.get()));
		List<Long> sorted = new ArrayList<>(latencies);
		Collections.sort(sorted);
		return new Result(requests, success.get(), failureCounts, elapsed, sorted);
	}

	/** LibraryException 이면 ErrorCode, 아니면 예외 클래스 이름 (데드락·락 타임아웃 등 확인용). */
	public static String reason(Throwable e) {
		if (e instanceof com.opensw.library.common.LibraryException le) {
			return le.errorCode().name();
		}
		Throwable root = e;
		while (root.getCause() != null && root.getCause() != root) {
			root = root.getCause();
		}
		return e.getClass().getSimpleName() + "(" + root.getClass().getSimpleName() + ")";
	}

	public record Result(int requests, int success, Map<String, Integer> failures, long elapsedNanos,
			List<Long> sortedLatencies) {

		public double elapsedMillis() {
			return elapsedNanos / 1_000_000.0;
		}

		public double throughput() {
			return requests / (elapsedNanos / 1_000_000_000.0);
		}

		public double percentileMillis(double p) {
			if (sortedLatencies.isEmpty()) {
				return 0;
			}
			int index = (int) Math.ceil(p / 100.0 * sortedLatencies.size()) - 1;
			return sortedLatencies.get(Math.max(0, index)) / 1_000_000.0;
		}

		public int failureCount() {
			return failures.values().stream().mapToInt(Integer::intValue).sum();
		}
	}
}
