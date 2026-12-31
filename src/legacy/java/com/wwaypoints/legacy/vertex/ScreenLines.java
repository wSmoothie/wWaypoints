package com.wwaypoints.legacy.vertex;

import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;

/**
 * Draws lines the way newer versions' line shader does: as rectangles exactly {@code width} pixels wide in any direction,
 * pulled towards the camera so the ground beside a block can't cover half of an edge. GL's own lines did neither, so
 * outlines looked thinner than in newer versions.
 */
final class ScreenLines {
	/** The shader's shrink towards the camera, and the extra offset of the line render types. */
	private static final double TOWARDS_CAMERA = (1.0 - 1.0 / 256.0) * (1.0 - 1.0 / 4096.0);
	private static final double NEAREST = 1.0E-4;

	private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
	private static final FloatBuffer VIEWPORT = BufferUtils.createFloatBuffer(16);

	private ScreenLines() {
	}

	/** {@code positions} holds x, y, z per vertex, {@code colors} packed RGBA; every two vertices are one line. */
	static void draw(double[] positions, int[] colors, int count, float width) {
		double[] view = matrix(GL11.GL_MODELVIEW_MATRIX);
		double[] projection = matrix(GL11.GL_PROJECTION_MATRIX);
		VIEWPORT.clear();
		GL11.glGetFloat(GL11.GL_VIEWPORT, VIEWPORT);
		double halfWidth = width / VIEWPORT.get(2);
		double halfHeight = width / VIEWPORT.get(3);

		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
		// Reused for every line: a big clump has thousands of them each frame
		double[] start = new double[4], end = new double[4], seen = new double[4], corners = new double[12];
		for (int i = 0; i + 1 < count; i += 2) {
			clip(view, projection, positions, i * 3, seen, start);
			clip(view, projection, positions, i * 3 + 3, seen, end);
			if (!corners(start, end, halfWidth, halfHeight, corners)) continue;
			int color = colors[i];
			for (int corner = 0; corner < 12; corner += 3) {
				buffer.vertex(corners[corner], corners[corner + 1], corners[corner + 2])
					.color((color >>> 24) & 0xFF, (color >>> 16) & 0xFF, (color >>> 8) & 0xFF, color & 0xFF).nextVertex();
			}
		}
		tesselator.end();
		GlStateManager.popMatrix();
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.popMatrix();
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
	}

	/**
	 * The rectangle around a line between two clip-space points (x, y, z, w), as four x, y, z corners in screen space from -1
	 * to 1. {@code perPixelX} and {@code perPixelY} are half the line's width there. False when all of it is behind the camera.
	 */
	static boolean corners(double[] start, double[] end, double perPixelX, double perPixelY, double[] out) {
		if (!cutBehindCamera(start, end)) return false;
		double x1 = start[0] / start[3], y1 = start[1] / start[3], z1 = start[2] / start[3];
		double x2 = end[0] / end[3], y2 = end[1] / end[3], z2 = end[2] / end[3];
		// Measured in pixels, since the screen is wider than it is tall
		double pixelsX = (x2 - x1) / perPixelX;
		double pixelsY = (y2 - y1) / perPixelY;
		double length = Math.hypot(pixelsX, pixelsY);
		if (length < 1.0E-9) return false;
		double sideX = -pixelsY / length * perPixelX;
		double sideY = pixelsX / length * perPixelY;
		put(out, 0, x1 + sideX, y1 + sideY, z1);
		put(out, 3, x1 - sideX, y1 - sideY, z1);
		put(out, 6, x2 - sideX, y2 - sideY, z2);
		put(out, 9, x2 + sideX, y2 + sideY, z2);
		return true;
	}

	/** Shortens a line that starts or ends behind the near plane; dividing by its depth would mirror that end. */
	private static boolean cutBehindCamera(double[] start, double[] end) {
		double before = start[2] + start[3];
		double after = end[2] + end[3];
		if (before < NEAREST && after < NEAREST) return false;
		if (before < NEAREST) move(start, end, (NEAREST - before) / (after - before));
		else if (after < NEAREST) move(end, start, (NEAREST - after) / (before - after));
		return true;
	}

	private static void move(double[] point, double[] towards, double amount) {
		for (int i = 0; i < 4; i++) point[i] += (towards[i] - point[i]) * amount;
	}

	private static void put(double[] out, int at, double x, double y, double z) {
		out[at] = x;
		out[at + 1] = y;
		out[at + 2] = z;
	}

	private static void clip(double[] view, double[] projection, double[] positions, int at, double[] seen, double[] out) {
		apply(view, positions[at], positions[at + 1], positions[at + 2], 1.0, seen);
		apply(projection, seen[0] * TOWARDS_CAMERA, seen[1] * TOWARDS_CAMERA, seen[2] * TOWARDS_CAMERA, seen[3], out);
	}

	private static void apply(double[] matrix, double x, double y, double z, double w, double[] out) {
		for (int row = 0; row < 4; row++) out[row] = matrix[row] * x + matrix[row + 4] * y + matrix[row + 8] * z + matrix[row + 12] * w;
	}

	private static double[] matrix(int name) {
		MATRIX.clear();
		GL11.glGetFloat(name, MATRIX);
		double[] out = new double[16];
		for (int i = 0; i < 16; i++) out[i] = MATRIX.get(i);
		return out;
	}
}
