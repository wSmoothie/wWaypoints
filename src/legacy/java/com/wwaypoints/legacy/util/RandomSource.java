package com.wwaypoints.legacy.util;

import java.util.Random;

/** 1.8.9 stand-in for Mojang's {@code RandomSource}, over {@link Random}. */
public final class RandomSource {
	private final Random random;

	private RandomSource(Random random) {
		this.random = random;
	}

	public static RandomSource create() {
		return new RandomSource(new Random());
	}

	public static RandomSource create(long seed) {
		return new RandomSource(new Random(seed));
	}

	public int nextInt() {
		return random.nextInt();
	}

	public int nextInt(int bound) {
		return random.nextInt(bound);
	}

	public int nextIntBetweenInclusive(int min, int max) {
		return min + random.nextInt(max - min + 1);
	}

	public long nextLong() {
		return random.nextLong();
	}

	public float nextFloat() {
		return random.nextFloat();
	}

	public double nextDouble() {
		return random.nextDouble();
	}

	public boolean nextBoolean() {
		return random.nextBoolean();
	}

	public double nextGaussian() {
		return random.nextGaussian();
	}

	public void setSeed(long seed) {
		random.setSeed(seed);
	}
}
