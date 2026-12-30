package com.wwaypoints.legacy.vertex;

import net.minecraft.client.render.platform.GlStateManager;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 1.8.9 stand-in for Mojang's {@code PoseStack} (and the 2D {@code Matrix3x2fStack} GUI code moved to). It keeps a real
 * matrix stack so batched world geometry is transformed when each vertex is added ({@link VertexConsumer#vertex}). A
 * GUI pose stack also mirrors every change into the fixed-function GL matrix, because GUI drawing happens at once.
 */
public final class PoseStack {
	private final boolean mirrorToGl;
	private final Deque<Matrix> stack = new ArrayDeque<>();

	/** A pose stack for batched geometry: transforms stay on the CPU. */
	public PoseStack() {
		this(false);
	}

	public PoseStack(boolean mirrorToGl) {
		this.mirrorToGl = mirrorToGl;
		stack.push(Matrix.identity());
	}

	public void pushPose() {
		stack.push(stack.peek().copy());
		if (mirrorToGl) GlStateManager.pushMatrix();
	}

	public void popPose() {
		if (stack.size() <= 1) return;
		stack.pop();
		if (mirrorToGl) GlStateManager.popMatrix();
	}

	public void pushMatrix() {
		pushPose();
	}

	public void popMatrix() {
		popPose();
	}

	public void translate(double x, double y, double z) {
		stack.peek().translate(x, y, z);
		if (mirrorToGl) GlStateManager.translated(x, y, z);
	}

	public void translate(float x, float y, float z) {
		translate((double) x, y, z);
	}

	public void translate(float x, float y) {
		translate(x, y, 0.0);
	}

	public void scale(float x, float y, float z) {
		stack.peek().scale(x, y, z);
		if (mirrorToGl) GlStateManager.scalef(x, y, z);
	}

	public void scale(float x, float y) {
		scale(x, y, 1.0F);
	}

	/** Rotation about the screen's z axis, in radians (the 2D stack's {@code rotate}). */
	public void rotate(float radians) {
		rotateDegrees((float) Math.toDegrees(radians), 0.0F, 0.0F, 1.0F);
	}

	/** Rotation in degrees about an axis. */
	public void rotateDegrees(float degrees, float x, float y, float z) {
		stack.peek().rotate(Math.toRadians(degrees), x, y, z);
		if (mirrorToGl) GlStateManager.rotatef(degrees, x, y, z);
	}

	public void mulPose(com.wwaypoints.legacy.math.Axis.Rotation rotation) {
		rotateDegrees((float) Math.toDegrees(rotation.radians()), rotation.x(), rotation.y(), rotation.z());
	}

	public Pose last() {
		return new Pose(stack.peek().copy());
	}

	/** Pops anything a caller left pushed, so one bad frame can't corrupt the next. */
	public void restore() {
		while (stack.size() > 1) popPose();
	}

	/** Mojang's {@code PoseStack.Pose}: the current transform. */
	public static final class Pose {
		private final Matrix matrix;

		Pose(Matrix matrix) {
			this.matrix = matrix;
		}

		public Matrix pose() {
			return matrix;
		}

		/** Normals aren't used by wWaypoints' untextured, unlit geometry. */
		public Matrix normal() {
			return matrix;
		}
	}

	/** A 4x4 affine transform, row-major. */
	public static final class Matrix {
		private final double[] m;

		private Matrix(double[] m) {
			this.m = m;
		}

		static Matrix identity() {
			return new Matrix(new double[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
		}

		Matrix copy() {
			return new Matrix(m.clone());
		}

		private void multiply(double[] other) {
			double[] out = new double[16];
			for (int row = 0; row < 4; row++) {
				for (int col = 0; col < 4; col++) {
					double sum = 0;
					for (int k = 0; k < 4; k++) sum += m[row * 4 + k] * other[k * 4 + col];
					out[row * 4 + col] = sum;
				}
			}
			System.arraycopy(out, 0, m, 0, 16);
		}

		void translate(double x, double y, double z) {
			multiply(new double[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1});
		}

		void scale(double x, double y, double z) {
			multiply(new double[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1});
		}

		void rotate(double radians, double x, double y, double z) {
			double length = Math.sqrt(x * x + y * y + z * z);
			if (length == 0) return;
			x /= length;
			y /= length;
			z /= length;
			double c = Math.cos(radians);
			double s = Math.sin(radians);
			double t = 1 - c;
			multiply(new double[] {
				t * x * x + c, t * x * y - s * z, t * x * z + s * y, 0,
				t * x * y + s * z, t * y * y + c, t * y * z - s * x, 0,
				t * x * z - s * y, t * y * z + s * x, t * z * z + c, 0,
				0, 0, 0, 1});
		}

		public float m00() {
			return (float) m[0];
		}

		public float m01() {
			return (float) m[4];
		}

		public float m10() {
			return (float) m[1];
		}

		public float m11() {
			return (float) m[5];
		}

		/** Transforms a point. */
		public double[] apply(double x, double y, double z) {
			return new double[] {
				m[0] * x + m[1] * y + m[2] * z + m[3],
				m[4] * x + m[5] * y + m[6] * z + m[7],
				m[8] * x + m[9] * y + m[10] * z + m[11]};
		}
	}
}
