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
		if (read.getColorModel().getColorSpace().getType() == java.awt.color.ColorSpace.TYPE_GRAY) {
			copyGrey(read, argb);
		} else {
			argb.getGraphics().drawImage(read, 0, 0, null);
		}
		return new NativeImage(argb);
	}

	/** Java converts a grey picture's brightness when drawing it; Mojang's loader takes the stored values as they are. */
	private static void copyGrey(BufferedImage grey, BufferedImage argb) {
		java.awt.image.Raster samples = grey.getRaster();
		int greyMax = (1 << samples.getSampleModel().getSampleSize(0)) - 1;
		boolean alpha = samples.getNumBands() > 1;
		int alphaMax = alpha ? (1 << samples.getSampleModel().getSampleSize(1)) - 1 : 1;
		for (int y = 0; y < grey.getHeight(); y++) {
			for (int x = 0; x < grey.getWidth(); x++) {
				int value = samples.getSample(x, y, 0) * 255 / greyMax;
				int opacity = alpha ? samples.getSample(x, y, 1) * 255 / alphaMax : 255;
				argb.setRGB(x, y, opacity << 24 | value << 16 | value << 8 | value);
			}
		}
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
