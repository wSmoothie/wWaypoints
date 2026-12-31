package com.wwaypoints.dev.parity;

import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

/**
 * Runs {@link ParityScript} against the live game. The script is ordinary sequential code on its own thread; every
 * step that touches the game goes through {@link #onClient} and runs at the end of a client tick.
 */
public final class ParityRunner {
	private static final String OUTPUT = System.getProperty("wwaypoints.parity.out", "");
	private static final ConcurrentLinkedQueue<Runnable> TASKS = new ConcurrentLinkedQueue<>();
	private static volatile long ticks;
	private static boolean started;

	private ParityRunner() {
	}

	public static void tick(Minecraft client) {
		if (OUTPUT.isEmpty()) return;
		ticks++;
		if (!started) {
			started = true;
			Thread script = new Thread(ParityRunner::run, "wWaypoints parity script");
			script.setDaemon(true);
			script.start();
		}
		for (Runnable task; (task = TASKS.poll()) != null; ) task.run();
	}

	private static void run() {
		Path out = Path.of(OUTPUT).toAbsolutePath();
		String outcome;
		try {
			Files.createDirectories(out.resolve("screenshots"));
			new ParityScript(out).run();
			outcome = "complete";
		} catch (Throwable failure) {
			java.io.StringWriter trace = new java.io.StringWriter();
			failure.printStackTrace(new java.io.PrintWriter(trace));
			outcome = "failed\n" + trace;
		}
		try {
			Files.writeString(out.resolve("outcome.txt"), outcome);
		} catch (java.io.IOException ignored) {
		}
		// The dedicated test game has nothing left to save, and shutdown hooks differ between versions.
		Runtime.getRuntime().halt(outcome.equals("complete") ? 0 : 3);
	}

	static <T> T onClient(Callable<T> action) throws Exception {
		CompletableFuture<T> result = new CompletableFuture<>();
		TASKS.add(() -> {
			try {
				result.complete(action.call());
			} catch (Throwable failure) {
				result.completeExceptionally(failure);
			}
		});
		return result.get(120, TimeUnit.SECONDS);
	}

	static void waitTicks(int count) throws InterruptedException {
		long end = ticks + count;
		while (ticks < end) Thread.sleep(5);
	}

	static void waitUntil(String what, int seconds, Callable<Boolean> condition) throws Exception {
		long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
		while (!onClient(condition)) {
			if (System.nanoTime() > end) throw new IllegalStateException("Timed out waiting for " + what + " with " + onClient(ParityGame::screen) + " open");
			waitTicks(4);
		}
	}
}
