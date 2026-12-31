package com.wwaypoints.legacy.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.manager.ReloadableResourceManager;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.resource.Identifier;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Arrays;

/**
 * The part of each letter's 8x8 cell the pixel font really fills, read from the active resource pack like newer versions
 * do. Label icons size and centre their letter by it.
 */
public final class GlyphInk {
	private static final Identifier SHEET = new Identifier("textures/font/ascii.png");
	private static final int CELLS = 16;
	private static final int CELL_UNITS = 8;

	private static BufferedImage sheet;
	private static boolean loaded;
	private static boolean listening;
	private static final float[][] CACHE = new float[128][];

	private GlyphInk() {
	}

	/** Left, top, right and bottom in font units, an empty array for a blank letter, or null when the font can't tell. */
	public static float[] of(char letter) {
		if (letter >= CACHE.length) return null;
		if (!loaded) load();
		if (sheet == null) return null;
		float[] ink = CACHE[letter];
		if (ink == null) CACHE[letter] = ink = scan(sheet, letter);
		return ink;
	}

	static float[] scan(BufferedImage sheet, int letter) {
		int cellWidth = sheet.getWidth() / CELLS;
		int cellHeight = sheet.getHeight() / CELLS;
		int originX = letter % CELLS * cellWidth;
		int originY = letter / CELLS * cellHeight;
		int left = cellWidth, top = cellHeight, right = 0, bottom = 0;
		for (int y = 0; y < cellHeight; y++) {
			for (int x = 0; x < cellWidth; x++) {
				if (sheet.getRGB(originX + x, originY + y) >>> 24 == 0) continue;
				left = Math.min(left, x);
				top = Math.min(top, y);
				right = Math.max(right, x + 1);
				bottom = Math.max(bottom, y + 1);
			}
		}
		if (right == 0) return new float[0];
		float unitsX = CELL_UNITS / (float) cellWidth;
		float unitsY = CELL_UNITS / (float) cellHeight;
		return new float[] {left * unitsX, top * unitsY, right * unitsX, bottom * unitsY};
	}

	private static void load() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.getResourceManager() == null) return;
		loaded = true;
		try (InputStream image = minecraft.getResourceManager().getResource(SHEET).asStream()) {
			sheet = TextureUtil.readImage(image);
		} catch (java.io.IOException | RuntimeException e) {
			sheet = null;
		}
		if (!listening && minecraft.getResourceManager() instanceof ReloadableResourceManager manager) {
			listening = true;
			manager.addListener(ignored -> {
				loaded = false;
				Arrays.fill(CACHE, null);
			});
		}
	}
}
