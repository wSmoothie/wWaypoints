package com.wwaypoints.legacy.world.phys.shapes;

import com.wwaypoints.legacy.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 1.8.9 stand-in for Mojang's {@code VoxelShape}: a block's shape as a list of boxes in block-local units (1.8.9
 * describes block shapes as boxes too, so nothing is lost).
 */
public final class VoxelShape {
	static final VoxelShape EMPTY = new VoxelShape(List.of());

	private final List<AABB> boxes;

	VoxelShape(List<AABB> boxes) {
		this.boxes = Collections.unmodifiableList(new ArrayList<>(boxes));
	}

	public boolean isEmpty() {
		return boxes.isEmpty();
	}

	public List<AABB> toAabbs() {
		return boxes;
	}

	/** The smallest box around the whole shape; throws on an empty shape, like Mojang's. */
	public AABB bounds() {
		if (boxes.isEmpty()) throw new UnsupportedOperationException("No bounds for empty shape.");
		AABB bounds = boxes.get(0);
		for (int i = 1; i < boxes.size(); i++) bounds = bounds.minmax(boxes.get(i));
		return bounds;
	}

	public VoxelShape move(double dx, double dy, double dz) {
		List<AABB> moved = new ArrayList<>(boxes.size());
		for (AABB box : boxes) moved.add(box.move(dx, dy, dz));
		return new VoxelShape(moved);
	}

	public void forAllBoxes(BoxConsumer consumer) {
		for (AABB box : boxes) consumer.consume(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
	}

	/**
	 * The outline edges of the whole shape, like Mojang's: the boxes are merged into one voxel grid (cells split at
	 * every box face), and a grid line is an edge where the four cells around it form a corner, that is one or three of
	 * them are filled, or two diagonal ones. Collinear pieces are joined.
	 */
	public void forAllEdges(BoxConsumer consumer) {
		if (boxes.isEmpty()) return;
		double[][] coords = {axisCoords(0), axisCoords(1), axisCoords(2)};
		int nx = coords[0].length - 1, ny = coords[1].length - 1, nz = coords[2].length - 1;
		boolean[][][] full = new boolean[nx][ny][nz];
		for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) for (int k = 0; k < nz; k++) {
			double cx = (coords[0][i] + coords[0][i + 1]) / 2, cy = (coords[1][j] + coords[1][j + 1]) / 2, cz = (coords[2][k] + coords[2][k + 1]) / 2;
			for (AABB box : boxes) {
				if (cx > box.minX && cx < box.maxX && cy > box.minY && cy < box.maxY && cz > box.minZ && cz < box.maxZ) {
					full[i][j][k] = true;
					break;
				}
			}
		}
		int[] size = {nx, ny, nz};
		for (int axis = 0; axis < 3; axis++) {
			int u = axis == 0 ? 1 : 0;
			int v = axis == 2 ? 1 : 2;
			for (int a = 0; a <= size[u]; a++) {
				for (int b = 0; b <= size[v]; b++) {
					int runStart = -1;
					for (int c = 0; c <= size[axis]; c++) {
						boolean edge = c < size[axis] && isCorner(full, size, axis, u, v, a, b, c);
						if (edge && runStart < 0) runStart = c;
						if (!edge && runStart >= 0) {
							emit(consumer, coords, axis, u, v, a, b, runStart, c);
							runStart = -1;
						}
					}
				}
			}
		}
	}

	private static boolean isCorner(boolean[][][] full, int[] size, int axis, int u, int v, int a, int b, int c) {
		boolean lowLow = filled(full, size, axis, u, v, a - 1, b - 1, c);
		boolean highLow = filled(full, size, axis, u, v, a, b - 1, c);
		boolean lowHigh = filled(full, size, axis, u, v, a - 1, b, c);
		boolean highHigh = filled(full, size, axis, u, v, a, b, c);
		int count = (lowLow ? 1 : 0) + (highLow ? 1 : 0) + (lowHigh ? 1 : 0) + (highHigh ? 1 : 0);
		return count == 1 || count == 3 || count == 2 && lowLow == highHigh;
	}

	private static boolean filled(boolean[][][] full, int[] size, int axis, int u, int v, int a, int b, int c) {
		if (a < 0 || b < 0 || a >= size[u] || b >= size[v]) return false;
		int[] index = new int[3];
		index[axis] = c;
		index[u] = a;
		index[v] = b;
		return full[index[0]][index[1]][index[2]];
	}

	private static void emit(BoxConsumer consumer, double[][] coords, int axis, int u, int v, int a, int b, int from, int to) {
		double[] start = new double[3];
		double[] end = new double[3];
		start[u] = end[u] = coords[u][a];
		start[v] = end[v] = coords[v][b];
		start[axis] = coords[axis][from];
		end[axis] = coords[axis][to];
		consumer.consume(start[0], start[1], start[2], end[0], end[1], end[2]);
	}

	private double[] axisCoords(int axis) {
		java.util.TreeSet<Double> values = new java.util.TreeSet<>();
		for (AABB box : boxes) {
			values.add(axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ);
			values.add(axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ);
		}
		double[] out = new double[values.size()];
		int i = 0;
		for (double value : values) out[i++] = value;
		return out;
	}

	public VoxelShape optimize() {
		return this;
	}

	@FunctionalInterface
	public interface BoxConsumer {
		void consume(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
	}
}
