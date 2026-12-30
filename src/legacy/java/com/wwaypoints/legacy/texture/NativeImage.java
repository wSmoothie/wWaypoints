package com.wwaypoints.legacy.texture;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/**
 * 1.8.9 stand-in for Mojang's {@code NativeImage}, over a {@link BufferedImage}. Pixels are read and written in
 * Mojang's packed ABGR order, as the shared code expects.
 */
public final class NativeImage implements AutoCloseable {
	private BufferedImage image;

	public NativeImage(int width, int height, boolean ignoredClear) {
		this(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB));
	}

	public NativeImage(int width, int height) {
		this(width, height, true);
	}

	private NativeImage(BufferedImage image) {
		this.image = image;
	}

	public static NativeImage read(byte[] bytes) throws IOException {
		return read(new java.io.ByteArrayInputStream(bytes));
	}

	public static NativeImage read(InputStream in) throws IOException {
		BufferedImage read = ImageIO.read(in);
		if (read == null) throw new IOException("Not a readable image");
		BufferedImage argb = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
		argb.getGraphics().drawImage(read, 0, 0, null);
		return new NativeImage(argb);
	}

	public BufferedImage unwrap() {
		return image;
	}

	public int getWidth() {
		return image.getWidth();
	}

	public int getHeight() {
		return image.getHeight();
	}

	/** ABGR, like Mojang's. */
	public int getPixelRGBA(int x, int y) {
		return swapRedBlue(image.getRGB(x, y));
	}

	public void setPixelRGBA(int x, int y, int abgr) {
		image.setRGB(x, y, swapRedBlue(abgr));
	}

	/** ARGB, like Mojang's newer {@code getPixel}. */
	public int getPixel(int x, int y) {
		return image.getRGB(x, y);
	}

	public void setPixel(int x, int y, int argb) {
		image.setRGB(x, y, argb);
	}

	public void fillRect(int x, int y, int width, int height, int abgr) {
		int argb = swapRedBlue(abgr);
		for (int dy = 0; dy < height; dy++) {
			for (int dx = 0; dx < width; dx++) image.setRGB(x + dx, y + dy, argb);
		}
	}

	private static int swapRedBlue(int color) {
		return (color & 0xFF00FF00) | (color & 0xFF) << 16 | (color >> 16) & 0xFF;
	}

	@Override
	public void close() {
		image = null;
	}
}
