package com.wwaypoints.legacy.vertex;

import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1.8.9 stand-in for Mojang's {@code MultiBufferSource}: vertices are collected per {@link RenderType} and drawn with
 * the 1.8.9 Tesselator, under that type's GL state, when the batch ends.
 */
public interface MultiBufferSource {
	VertexConsumer getBuffer(RenderType type);

	static BufferSource immediate(BufferBuilder builder) {
		return new BufferSource();
	}

	/** Mojang's immediate buffer source. */
	final class BufferSource implements MultiBufferSource {
		private final Map<RenderType, Batch> batches = new LinkedHashMap<>();

		@Override
		public VertexConsumer getBuffer(RenderType type) {
			return batches.computeIfAbsent(type, Batch::new);
		}

		public void endBatch() {
			for (Batch batch : batches.values()) batch.draw();
			batches.clear();
		}

		public void endBatch(RenderType type) {
			Batch batch = batches.remove(type);
			if (batch != null) batch.draw();
		}

		public void endLastBatch() {
			endBatch();
		}
	}

	/** One render type's vertices: x, y, z and packed RGBA per vertex. */
	final class Batch implements VertexConsumer {
		private final RenderType type;
		private double[] positions = new double[3 * 64];
		private int[] colors = new int[64];
		private int count;
		private double x;
		private double y;
		private double z;
		private int rgba = -1;

		Batch(RenderType type) {
			this.type = type;
		}

		@Override
		public VertexConsumer vertex(double x, double y, double z) {
			this.x = x;
			this.y = y;
			this.z = z;
			return this;
		}

		@Override
		public VertexConsumer color(int r, int g, int b, int a) {
			rgba = (r & 0xFF) << 24 | (g & 0xFF) << 16 | (b & 0xFF) << 8 | (a & 0xFF);
			return this;
		}

		@Override
		public void endVertex() {
			if (count == colors.length) {
				positions = java.util.Arrays.copyOf(positions, positions.length * 2);
				colors = java.util.Arrays.copyOf(colors, colors.length * 2);
			}
			positions[count * 3] = x;
			positions[count * 3 + 1] = y;
			positions[count * 3 + 2] = z;
			colors[count] = rgba;
			count++;
		}

		void draw() {
			if (count == 0) return;
			type.setupRenderState();
			Tesselator tesselator = Tesselator.getInstance();
			net.minecraft.client.render.vertex.BufferBuilder buffer = tesselator.getBuffer();
			buffer.begin(type.glMode(), DefaultVertexFormat.POSITION_COLOR);
			// Mojang draws lines slightly closer to the camera, so far edges don't flicker against their block
			double scale = type.isLines() && type.isDepthTested() ? 1.0 - 1.0 / 4096.0 : 1.0;
			for (int i = 0; i < count; i++) {
				int c = colors[i];
				buffer.vertex(positions[i * 3] * scale, positions[i * 3 + 1] * scale, positions[i * 3 + 2] * scale)
					.color((c >>> 24) & 0xFF, (c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF).nextVertex();
			}
			tesselator.end();
			type.clearRenderState();
			count = 0;
		}
	}
}
