//? if <1.21.5 && fabric && !ornithe {
/*package com.wwaypoints.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.wwaypoints.client.mixin.LegacyRenderStateShardAccessor;
import com.wwaypoints.client.mixin.LegacyRenderTypeInvoker;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.OptionalDouble;

final class LegacyRenderTypes {
	private LegacyRenderTypes() {
	}

	static RenderType lines(String name, boolean throughWalls, float lineWidth) {
		RenderType.CompositeState state = baseState()
			.setShaderState(LegacyRenderStateShardAccessor.wwaypoints$linesShader())
			.setDepthTestState(throughWalls
				? LegacyRenderStateShardAccessor.wwaypoints$noDepthTest()
				: LegacyRenderStateShardAccessor.wwaypoints$lequalDepthTest())
			.setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(lineWidth)))
			.createCompositeState(RenderType.OutlineProperty.NONE);
		return LegacyRenderTypeInvoker.wwaypoints$create(
			"wwaypoints_" + name,
			DefaultVertexFormat.POSITION_COLOR_NORMAL,
			VertexFormat.Mode.LINES,
			RenderType.TRANSIENT_BUFFER_SIZE,
			state
		);
	}

	static RenderType filled(String name, boolean throughWalls) {
		RenderType.CompositeState state = baseState()
			.setShaderState(LegacyRenderStateShardAccessor.wwaypoints$positionColorShader())
			.setDepthTestState(throughWalls
				? LegacyRenderStateShardAccessor.wwaypoints$noDepthTest()
				: LegacyRenderStateShardAccessor.wwaypoints$lequalDepthTest())
			.createCompositeState(RenderType.OutlineProperty.NONE);
		return LegacyRenderTypeInvoker.wwaypoints$create(
			"wwaypoints_" + name,
			DefaultVertexFormat.POSITION_COLOR,
			VertexFormat.Mode.QUADS,
			RenderType.TRANSIENT_BUFFER_SIZE,
			state
		);
	}

	private static RenderType.CompositeState.CompositeStateBuilder baseState() {
		return RenderType.CompositeState.builder()
			.setTextureState(LegacyRenderStateShardAccessor.wwaypoints$noTexture())
			.setTransparencyState(LegacyRenderStateShardAccessor.wwaypoints$translucentTransparency())
			.setCullState(LegacyRenderStateShardAccessor.wwaypoints$noCull())
			.setLightmapState(LegacyRenderStateShardAccessor.wwaypoints$noLightmap())
			.setOverlayState(LegacyRenderStateShardAccessor.wwaypoints$noOverlay())
			.setLayeringState(LegacyRenderStateShardAccessor.wwaypoints$viewOffsetLayering())
			.setOutputState(LegacyRenderStateShardAccessor.wwaypoints$mainTarget())
			.setTexturingState(LegacyRenderStateShardAccessor.wwaypoints$defaultTexturing())
			.setWriteMaskState(LegacyRenderStateShardAccessor.wwaypoints$colorWrite());
	}
}
*///?} elif ornithe {
/*package com.wwaypoints.client;

import net.minecraft.client.renderer.rendertype.RenderType;

// 1.8.9: fixed-function GL state stands in for the render state shards
final class LegacyRenderTypes {
	private LegacyRenderTypes() {
	}

	static RenderType lines(String name, boolean throughWalls, float lineWidth) {
		return RenderType.lines("wwaypoints_" + name, throughWalls, lineWidth);
	}

	static RenderType filled(String name, boolean throughWalls) {
		return RenderType.filled("wwaypoints_" + name, throughWalls);
	}
}
*///?}
