package com.wwaypoints.legacy.fabric.api.client.rendering.v1;

import com.wwaypoints.legacy.client.Camera;
import com.wwaypoints.legacy.vertex.MultiBufferSource;
import com.wwaypoints.legacy.vertex.PoseStack;

/** Stand-in for Fabric API's world render context on Ornithe. Geometry is drawn relative to {@link #camera()}. */
public interface WorldRenderContext {
	PoseStack matrixStack();

	default PoseStack matrices() {
		return matrixStack();
	}

	MultiBufferSource consumers();

	Camera camera();

	float tickDelta();

	/** Newer Fabric's submit queue; there is none on 1.8.9. */
	default Object commandQueue() {
		return null;
	}
}
