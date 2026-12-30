package com.wwaypoints.legacy.vertex;

/**
 * 1.8.9 stand-in for Mojang's 1.20 {@code VertexConsumer}. A position given with a pose matrix is transformed by it at
 * once, as Mojang's are. Normals, UVs and light are not used by wWaypoints' untextured, unlit geometry and are
 * dropped.
 */
public interface VertexConsumer {
	VertexConsumer vertex(double x, double y, double z);

	VertexConsumer color(int r, int g, int b, int a);

	void endVertex();

	/** A point transformed by the pose it was added under. */
	default VertexConsumer vertex(PoseStack.Matrix matrix, float x, float y, float z) {
		double[] p = matrix.apply(x, y, z);
		return vertex(p[0], p[1], p[2]);
	}

	default VertexConsumer addVertex(PoseStack.Pose pose, float x, float y, float z) {
		return vertex(pose.pose(), x, y, z);
	}

	default VertexConsumer addVertex(float x, float y, float z) {
		return vertex(x, y, z);
	}

	default VertexConsumer color(float r, float g, float b, float a) {
		return color((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
	}

	default VertexConsumer color(int argb) {
		return color((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
	}

	default VertexConsumer setColor(int r, int g, int b, int a) {
		return color(r, g, b, a);
	}

	default VertexConsumer setColor(int argb) {
		return color(argb);
	}

	default VertexConsumer normal(PoseStack.Matrix normal, float x, float y, float z) {
		return this;
	}

	default VertexConsumer normal(float x, float y, float z) {
		return this;
	}

	default VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}

	default VertexConsumer setNormal(PoseStack.Pose pose, float x, float y, float z) {
		return this;
	}

	default VertexConsumer uv(float u, float v) {
		return this;
	}

	default VertexConsumer overlayCoords(int overlay) {
		return this;
	}

	default VertexConsumer uv2(int light) {
		return this;
	}

	default VertexConsumer setLineWidth(float width) {
		return this;
	}
}
