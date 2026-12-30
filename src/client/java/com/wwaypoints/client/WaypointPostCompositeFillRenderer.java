//? if !ornithe {
package com.wwaypoints.client;

//? if >=1.21.6 {
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
//?}
//? if >=1.21.11 {
import com.wwaypoints.client.mixin.RenderTypeInvoker;
//?}
//? if >=1.21.6 {
import net.minecraft.client.Minecraft;
//? if <26.2
import net.minecraft.client.renderer.MultiBufferSource;
//?}
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.LayeringTransform;
//? if <26.3
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
//?} else {
/*import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
*///?}
//? if >=1.21.6 {
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
//?}

/**
 * Renders waypoint fill after Iris has finished the world image, while Minecraft's main target
 * still retains world depth. This keeps the shader pack from replacing the alpha-preserving
 * pipeline and still lets opaque world geometry occlude the fill.
 */
final class WaypointPostCompositeFillRenderer {
	//? if >=1.21.6 {
	private static final ByteBufferBuilder IMMEDIATE_BUILDER = new ByteBufferBuilder(256 * 1024);
	private static volatile RenderType renderType;
	private static volatile RenderType doubleSidedRenderType;
	private static volatile Matrix4f capturedModelView;
	private static volatile GpuBufferSlice capturedProjection;
	private static volatile ProjectionType capturedProjectionType;
	private static volatile Vec3 capturedCameraPos;
	private static volatile boolean capturedFrameReady;
	private static volatile java.lang.invoke.MethodHandle irisShaderPackInUse;
	private static volatile boolean irisApiLookupFailed;

	private WaypointPostCompositeFillRenderer() {
	}

	static boolean captureFrame() {
		//? if >=26.2 {
		/*return false;
		*///?} else {
		capturedFrameReady = false;
		if (!isIrisShaderPackInUse()) {
			return false;
		}

		Minecraft minecraft = Minecraft.getInstance();
		capturedModelView = new Matrix4f(RenderSystem.getModelViewMatrix());
		capturedProjection = RenderSystem.getProjectionMatrixBuffer();
		capturedProjectionType = RenderSystem.getProjectionType();
		capturedCameraPos = minecraft.gameRenderer.getMainCamera().position();
		capturedFrameReady = true;
		return true;
		//?}
	}

	static void renderCapturedFrame() {
		//? if <26.2 {
		if (!capturedFrameReady) {
			return;
		}
		capturedFrameReady = false;

		Matrix4f modelView = capturedModelView;
		GpuBufferSlice projection = capturedProjection;
		ProjectionType projectionType = capturedProjectionType;
		Vec3 cameraPos = capturedCameraPos;
		if (!isIrisShaderPackInUse()
			|| modelView == null
			|| projection == null
			|| projectionType == null
			|| cameraPos == null) {
			return;
		}

		PoseStack matrices = new PoseStack();
		IMMEDIATE_BUILDER.clear();
		MultiBufferSource consumers = MultiBufferSource.immediate(IMMEDIATE_BUILDER);
		Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
		GpuBufferSlice priorProjection = RenderSystem.getProjectionMatrixBuffer();
		ProjectionType priorProjectionType = RenderSystem.getProjectionType();
		modelViewStack.pushMatrix();
		modelViewStack.set(modelView);
		RenderSystem.setProjectionMatrix(projection, projectionType);
		try {
			WaypointWorldRenderer.renderPostCompositeFills(matrices, consumers, cameraPos);
		} finally {
			RenderSystem.setProjectionMatrix(priorProjection, priorProjectionType);
			modelViewStack.popMatrix();
		}
		//?}
	}

	static RenderType renderType(boolean doubleSided) {
		RenderType cached = doubleSided ? doubleSidedRenderType : renderType;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointPostCompositeFillRenderer.class) {
			cached = doubleSided ? doubleSidedRenderType : renderType;
			if (cached != null) {
				return cached;
			}

			String suffix = doubleSided ? "_double_sided" : "";
			RenderPipeline pipeline = RenderPipelineBuilderCompat.builder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/post_composite_filled" + suffix)
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(!doubleSided)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
				.withDepthTestFunction(RenderPipelineBuilderCompat.visibleDepthTestFunction())
				// Shader-pack TAA jitters the stored world depth by under one pixel.
				// A one-slope-unit polygon bias keeps this unjittered post-composite pass
				// on the visible side of the changing depth sample.
				.withDepthBias(RenderPipelineBuilderCompat.towardCameraDepthBias(),
					RenderPipelineBuilderCompat.towardCameraDepthBias())
				.withDepthWrite(false)
				.build();

			//? if >=1.21.11 {
			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				//? if <26.3
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			RenderType created = RenderTypeInvoker.wwaypoints$create("wwaypoints_post_composite_filled" + suffix, setup);
			//?} else {
			/*RenderType created = RenderPipelineStateFactory.create(
				"wwaypoints_post_composite_filled" + suffix, pipeline, java.util.OptionalDouble.empty());
			*///?}
			if (doubleSided) {
				doubleSidedRenderType = created;
			} else {
				renderType = created;
			}
			return created;
		}
	}

	private static boolean isIrisShaderPackInUse() {
		if (irisApiLookupFailed || !com.wwaypoints.client.compat.LoaderPlatform.isModLoaded("iris")) {
			return false;
		}
		try {
			java.lang.invoke.MethodHandle shaderPackInUse = irisShaderPackInUse;
			if (shaderPackInUse == null) {
				Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.publicLookup();
				Object apiInstance = lookup.findStatic(
					apiClass,
					"getInstance",
					java.lang.invoke.MethodType.methodType(apiClass)
				).invoke();
				shaderPackInUse = lookup.findVirtual(
					apiClass,
					"isShaderPackInUse",
					java.lang.invoke.MethodType.methodType(boolean.class)
				).bindTo(apiInstance);
				irisShaderPackInUse = shaderPackInUse;
			}
			return (boolean) shaderPackInUse.invoke();
		} catch (Throwable ignored) {
			irisApiLookupFailed = true;
			return false;
		}
	}
	//?} else {
	/*private WaypointPostCompositeFillRenderer() {
	}

	static boolean captureFrame() {
		return false;
	}

	static void renderCapturedFrame() {
	}

	static RenderType renderType(boolean doubleSided) {
		return WaypointBlockRenderTypes.depthFilled();
	}
	*///?}
}
//?} else {
/*package com.wwaypoints.client;

import net.minecraft.client.renderer.rendertype.RenderType;

// 1.8.9: no shader pipeline to composite after, so fills are drawn with the world like everything else
final class WaypointPostCompositeFillRenderer {
	private static RenderType single;
	private static RenderType doubled;

	private WaypointPostCompositeFillRenderer() {
	}

	static boolean captureFrame() {
		return false;
	}

	static void renderCapturedFrame() {
	}

	static RenderType renderType(boolean doubleSided) {
		if (doubleSided) {
			if (doubled == null) doubled = RenderType.filled("wwaypoints_post_composite_double", false);
			return doubled;
		}
		if (single == null) single = RenderType.filled("wwaypoints_post_composite", false);
		return single;
	}
}
*///?}
