package com.wwaypoints.legacy.texture;

/** 1.8.9 stand-in for Mojang's {@code DynamicTexture}: a GL texture made from a {@link NativeImage}. */
public final class DynamicTexture implements AutoCloseable {
	private final NativeImage pixels;
	private net.minecraft.client.render.texture.DynamicTexture texture;

	public DynamicTexture(NativeImage pixels) {
		this.pixels = pixels;
		this.texture = new net.minecraft.client.render.texture.DynamicTexture(pixels.unwrap());
	}

	public DynamicTexture(java.util.function.Supplier<String> ignoredLabel, NativeImage pixels) {
		this(pixels);
	}

	public net.minecraft.client.render.texture.DynamicTexture unwrap() {
		return texture;
	}

	public NativeImage getPixels() {
		return pixels;
	}

	/** Sends changed pixels to the GPU. */
	public void upload() {
		java.awt.image.BufferedImage image = pixels.unwrap();
		int[] target = texture.getPixels();
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), target, 0, image.getWidth());
		texture.upload();
	}

	@Override
	public void close() {
		if (texture != null) {
			texture.clearGlId();
			texture = null;
		}
	}
}
