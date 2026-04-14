package com.wwaypoints.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.wwaypoints.client.mixin.RenderSetupAccessor;
import com.wwaypoints.client.mixin.RenderSetupTextureBindingAccessor;
import com.wwaypoints.client.mixin.RenderTypeAccessor;
import com.wwaypoints.client.mixin.RenderTypeInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import com.wwaypoints.wWaypoints;
import com.wwaypoints.wWaypointsClient;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Supplier;

public final class WaypointWorldRenderer {
	/**
	 * Waypoints are effectively "infinite range" (no user slider), but we keep a very large hard cap
	 * to avoid pathological per-frame work when a world has many waypoints spread across huge distances.
	 */
	private static final double WAYPOINT_RENDER_DISTANCE_HARD_CAP = 16384.0;
	/**
	 * Labels are more sensitive to precision issues than block boxes. Keep a slightly smaller hard cap as a final
	 * fallback for stability at extreme distances.
	 */
	private static final double LABEL_RENDER_DISTANCE_HARD_CAP = 10000.0;
	/**
	 * Clamp the distance used for "constant screen size" pixel scaling so the world-space label size does not
	 * grow without bound at very long distances (which can cause precision issues and angle-dependent jitter).
	 */
	private static final float LABEL_SCALE_GROW_START = 50.0f;
	private static final float LABEL_SCALE_GROW_END = 400.0f;
	private static final double HIDE_FADE_RANGE_BLOCKS = 8.0;
	private static final int DISTANCE_NEAR_FADE_START_BLOCKS = 20;
	private static final int DISTANCE_NEAR_FADE_END_BLOCKS = 16;
	// Hoplite supply drops fade fully by 10 blocks, then get auto-removed by the client tick.
	private static final double HOPLITE_SUPPLY_FADE_START_BLOCKS = 15.0;
	private static final double HOPLITE_SUPPLY_FADE_END_BLOCKS = 10.0;
	// Death waypoints fade fully by 5 blocks (3D), then get auto-removed by the client tick.
	private static final double DEATH_WAYPOINT_FADE_START_BLOCKS = 7.5;
	private static final double DEATH_WAYPOINT_FADE_END_BLOCKS = 5.0;
	private static final ByteBufferBuilder IMMEDIATE_BUILDER = new ByteBufferBuilder(256 * 1024);
	private static volatile RenderType XRAY_LINES;
	private static volatile RenderType XRAY_FILLED;
	private static volatile RenderType XRAY_ICON_BG;
	private static volatile RenderType DEPTH_ICON_BG;
	private static volatile RenderType DEPTH_LINES;
	private static volatile RenderType DEPTH_FILLED;
	private static volatile WwConfig CURRENT_CONFIG;
	private static volatile WaypointManager REGISTERED_MANAGER;
	private static volatile Supplier<WwConfig> REGISTERED_CONFIG_SUPPLIER;
	private static final Map<RenderType, Map<Identifier, RenderType>> ITEM_XRAY_TYPES = new IdentityHashMap<>();
	private static final Map<RenderType, RenderType> MAIN_TARGET_TYPES = new IdentityHashMap<>();
	// Legacy caches (no longer used for label rendering; retained to avoid invasive deletions).
	private static final Map<RenderType, RenderType> MAIN_TARGET_NO_CULL_TYPES = new IdentityHashMap<>();
	private static final Map<RenderType, RenderType> MAIN_TARGET_NO_CULL_NO_DEPTH_TYPES = new IdentityHashMap<>();
	private static final Map<RenderType, RenderType> MAIN_TARGET_NO_CULL_NO_DEPTH_WRITE_TYPES = new IdentityHashMap<>();
	private static final float ICON_BASE_SCALE = 0.0013f;
	private static final float ICON_SIZE_PIXELS = 16.0f;
	private static final float ICON_BG_PAD = 2.0f;
	private static final float ICON_EYE_OFFSET = 2.62f;
	// Deterministic local layering for label components (in label space).
	private static final float LABEL_BG_Z = 0.0f;
	private static final float LABEL_DIM_Z = 0.0f;
	private static final float LABEL_TEXT_Z = 0.001f;
	private static final float LABEL_DIST_Z = 0.002f;
	private static final float LABEL_ICON_Z = 0.003f;
	private static final float LABEL_SHADOW_Z = LABEL_TEXT_Z;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final Quaternionf LABEL_FACING_ROTATION = new Quaternionf().rotationZ((float) Math.PI);
	private static final Quaternionf ITEM_LABEL_ROTATION = new Quaternionf().rotationY((float) Math.PI).rotateX((float) Math.PI);
	private static final ByteBuffer TMP_GL_BOOL = BufferUtils.createByteBuffer(1);
	private static final Map<String, DoubleRef> TMP_GROUP_MIN_DIST_SQ = new HashMap<>();
	private static final double[] TMP_CLUMP_AVG = new double[3];
	private static final LabelPassRunner LABEL_PASS_RUNNER = new LabelPassRunner();
	private static final MainTargetBufferSource TMP_MAIN_TARGET_SOURCE = new MainTargetBufferSource();
	private static final TrackingItemStackRenderState TMP_TRACKING_ITEM_STATE = new TrackingItemStackRenderState();
	private static final ImmediateSubmitNodeCollector TMP_ITEM_SUBMIT = new ImmediateSubmitNodeCollector();
	private static volatile FogRenderer NO_FOG_RENDERER;
	private static volatile GpuBufferSlice NO_FOG_SLICE;

	private WaypointWorldRenderer() {
	}

	private static PipelineBuilderCompat pipelineBuilder(RenderPipeline.Snippet... snippets) {
		return new PipelineBuilderCompat(RenderPipeline.builder(snippets));
	}

	private static CompareOp depthTestFunction(RenderPipeline pipeline) {
		DepthStencilState state = pipeline != null ? pipeline.getDepthStencilState() : null;
		return state != null ? state.depthTest() : CompareOp.ALWAYS_PASS;
	}

	private static boolean writeDepth(RenderPipeline pipeline) {
		DepthStencilState state = pipeline != null ? pipeline.getDepthStencilState() : null;
		return state != null && state.writeDepth();
	}

	private static float depthBiasScaleFactor(RenderPipeline pipeline) {
		DepthStencilState state = pipeline != null ? pipeline.getDepthStencilState() : null;
		return state != null ? state.depthBiasScaleFactor() : 0.0f;
	}

	private static float depthBiasConstant(RenderPipeline pipeline) {
		DepthStencilState state = pipeline != null ? pipeline.getDepthStencilState() : null;
		return state != null ? state.depthBiasConstant() : 0.0f;
	}

	private static ColorTargetState colorTargetState(RenderPipeline pipeline) {
		ColorTargetState state = pipeline != null ? pipeline.getColorTargetState() : null;
		return state != null ? state : ColorTargetState.DEFAULT;
	}

	private static boolean writeColor(RenderPipeline pipeline) {
		ColorTargetState state = colorTargetState(pipeline);
		return state.writeRed() || state.writeGreen() || state.writeBlue();
	}

	private static boolean writeAlpha(RenderPipeline pipeline) {
		return colorTargetState(pipeline).writeAlpha();
	}

	private static java.util.Optional<BlendFunction> blendFunction(RenderPipeline pipeline) {
		return colorTargetState(pipeline).blendFunction();
	}

	private static Object colorLogic(RenderPipeline pipeline) {
		return null;
	}

	public static void register(WaypointManager waypointManager, Supplier<WwConfig> configSupplier) {
		REGISTERED_MANAGER = waypointManager;
		REGISTERED_CONFIG_SUPPLIER = configSupplier;
	}

	/**
	 * Render during the world render pass. Called from {@link net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents}.
	 */
	public static void renderAfterEntities(LevelRenderContext context) {
		WaypointManager manager = REGISTERED_MANAGER;
		Supplier<WwConfig> supplier = REGISTERED_CONFIG_SUPPLIER;
		if (context == null || manager == null || supplier == null) {
			return;
		}
		PoseStack matrices = context.poseStack();
		if (matrices == null) {
			return;
		}

		MultiBufferSource consumers = context.bufferSource();
		boolean needsEndBatch = false;
		if (consumers == null) {
			IMMEDIATE_BUILDER.clear();
			consumers = MultiBufferSource.immediate(IMMEDIATE_BUILDER);
			needsEndBatch = true;
		}

		Object queue = context.submitNodeCollector();
		OrderedSubmitNodeCollector submit = (queue instanceof OrderedSubmitNodeCollector o) ? o : null;
		render(matrices, consumers, needsEndBatch, submit, manager, supplier);

		WwConfig cfg = supplier.get();
		// Labels are rendered in screen-space HUD overlay now.
	}

	/**
	 * Fallback render entrypoint for phases where the shared BufferSource has already been ended by vanilla.
	 * This uses an immediate buffer and flushes it ourselves.
	 */
	public static void renderEndMainImmediate(LevelRenderContext context) {
		WaypointManager manager = REGISTERED_MANAGER;
		Supplier<WwConfig> supplier = REGISTERED_CONFIG_SUPPLIER;
		if (context == null || manager == null || supplier == null) {
			return;
		}
		PoseStack matrices = context.poseStack();
		if (matrices == null) {
			return;
		}

		IMMEDIATE_BUILDER.clear();
		MultiBufferSource consumers = MultiBufferSource.immediate(IMMEDIATE_BUILDER);
		Object queue = context.submitNodeCollector();
		OrderedSubmitNodeCollector submit = (queue instanceof OrderedSubmitNodeCollector o) ? o : null;
		render(matrices, consumers, true, submit, manager, supplier);

		WwConfig cfg = supplier.get();
		// Labels are rendered in screen-space HUD overlay now.
	}

	private static void render(
		PoseStack matrices,
		MultiBufferSource consumers,
		boolean needsEndBatch,
		OrderedSubmitNodeCollector submit,
		WaypointManager waypointManager,
		Supplier<WwConfig> configSupplier
	) {
			WwConfig cfg = configSupplier.get();
			CURRENT_CONFIG = cfg;
			if (cfg == null) {
				return;
			}
			boolean hideActive = wWaypointsClient.areWaypointsHidden();
			int hideThreshold = Math.max(0, cfg.hideWaypointsDistanceThreshold);
			double hideThresholdSq = (double) hideThreshold * (double) hideThreshold;
			if (hideActive && hideThreshold <= 0) {
				return;
			}

		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}

		Vec3 cameraPos = mc.gameRenderer.getMainCamera().position();
		try {
			matrices.pushPose();

			double playerX = mc.player.getX();
			double playerY = mc.player.getY();
			double playerEyeY = mc.player.getEyeY();
			double playerZ = mc.player.getZ();
			double fadeOutRange = Math.max(0.0, cfg.waypointFadeOutRange);
			com.wwaypoints.client.WaypointMenuNavigation.State navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
			boolean allowPartyLink = isPartyLinkWorldDimension(mc);
			resetGroupMinDistSq();
			updateGroupMinDistSq(waypointManager, playerX, playerY, playerZ, navState, allowPartyLink);
			boolean renderBlocks = true;
			boolean itemFocus = wWaypointsClient.isWaypointMenuItemFocusActive();

			for (Waypoint waypoint : waypointManager.getInternal()) {
				if (!allowPartyLink && (wWaypointsClient.isPartyLinkManagedWaypoint(waypoint) || wWaypointsClient.isInPartyLinkFolder(waypoint))) {
					continue;
				}
				if (waypoint.getType() != Waypoint.Type.NORMAL && waypoint.getType() != Waypoint.Type.CLUMP) {
					continue;
				}
				if (waypointManager.isHiddenIncludingGroup(waypoint, navState)) continue;
				if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(waypoint.getId())) continue;
				if (!waypoint.getDisplayMode().includesBlock()) {
					continue;
				}

				WaypointManager.ResolvedSettings settings = waypointManager.resolveSettings(waypoint, cfg);
				int outlineAlpha = opacityPercentToAlpha(settings.outlineOpacityPercent, 255);
				int fillAlpha = opacityPercentToAlpha(settings.fillOpacityPercent, 64);
				float outlineThickness = Mth.clamp(settings.outlineThickness, 0.0f, 10.0f);

				double wx;
				double wy;
				double wz;
				if (waypoint.getType() == Waypoint.Type.CLUMP && waypointManager.clumpAverageInto(waypoint.getId(), TMP_CLUMP_AVG)) {
					wx = TMP_CLUMP_AVG[0] + 0.5;
					wy = TMP_CLUMP_AVG[1] + 1.0;
					wz = TMP_CLUMP_AVG[2] + 0.5;
				} else {
					wx = waypoint.getX() + 0.5;
					wy = waypoint.getY() + 1.0;
					wz = waypoint.getZ() + 0.5;
				}

				double dx = wx - playerX;
				double dy = wy - playerY;
				double dz = wz - playerZ;
				double distSq = dx * dx + dy * dy + dz * dz;
				double dist = Math.sqrt(distSq);

				// Cull block visuals to the game's render distance so outlines/fills don't show in fog/void.
				try {
					int chunks = mc.options != null ? mc.options.renderDistance().get() : 0;
					double maxBlocks = Math.max(2.0, chunks * 16.0);
					if (distSq > (maxBlocks * maxBlocks)) {
						continue;
					}
				} catch (Throwable ignored) {
				}
				float hideFade = 1.0f;
				if (hideActive) {
					if (distSq > hideThresholdSq) {
						continue;
					}
					double d = dist;
					double fadeStart = Math.max(0.0, hideThreshold - HIDE_FADE_RANGE_BLOCKS);
					if (d > fadeStart) {
						hideFade = (float) ((hideThreshold - d) / Math.max(0.001, HIDE_FADE_RANGE_BLOCKS));
						hideFade = Mth.clamp(hideFade, 0.0f, 1.0f);
						if (hideFade <= 0.02f) {
							continue;
						}
					}
				}
				float groupFade = 1.0f;
				String groupId = waypointManager.getGroupIdForWaypoint(waypoint.getId());
				if (!itemFocus && groupId != null) {
					double cutoff = Math.max(0.0, cfg.groupCollapseDistance);
					Waypoint group = waypointManager.getById(groupId);
					if (group != null && group.getType() == Waypoint.Type.GROUP && group.hasGroupCollapseDistanceOverride()) {
						cutoff = Math.max(0.0, group.getGroupCollapseDistanceOverride());
					}
					double groupCollapseDistSq = cutoff * cutoff;
					double minSq = groupMinDistSq(groupId);
					if (minSq != Double.POSITIVE_INFINITY && minSq > groupCollapseDistSq) {
						continue;
					}
					double d = minSq != Double.POSITIVE_INFINITY ? Math.sqrt(minSq) : dist;
					double start = Math.max(0.0, cutoff - 6.0);
					if (d >= cutoff) {
						groupFade = 0.0f;
					} else if (d > start) {
						groupFade = (float) (1.0 - (d - start) / (cutoff - start));
					}
					if (groupFade <= 0.0f) {
						continue;
					}
				}

				if (distSq > WAYPOINT_RENDER_DISTANCE_HARD_CAP * WAYPOINT_RENDER_DISTANCE_HARD_CAP) {
					continue;
				}

					float alphaMul = groupFade * hideFade;
					if (waypoint.isAutoSupplyDrop()) {
						double horiz = Math.sqrt(dx * dx + dz * dz);
						if (horiz <= HOPLITE_SUPPLY_FADE_END_BLOCKS) {
							continue;
						}
						if (horiz < HOPLITE_SUPPLY_FADE_START_BLOCKS) {
							double t = (horiz - HOPLITE_SUPPLY_FADE_END_BLOCKS) / Math.max(0.001, (HOPLITE_SUPPLY_FADE_START_BLOCKS - HOPLITE_SUPPLY_FADE_END_BLOCKS));
							alphaMul *= Mth.clamp((float) t, 0.0f, 1.0f);
						}
					}
					if (waypoint.isDeathWaypoint()) {
						if (dist <= DEATH_WAYPOINT_FADE_END_BLOCKS) {
							continue;
						}
						if (dist < DEATH_WAYPOINT_FADE_START_BLOCKS) {
							double t = (dist - DEATH_WAYPOINT_FADE_END_BLOCKS) / Math.max(0.001, (DEATH_WAYPOINT_FADE_START_BLOCKS - DEATH_WAYPOINT_FADE_END_BLOCKS));
							alphaMul *= Mth.clamp((float) t, 0.0f, 1.0f);
						}
					}
					alphaMul *= wWaypointsClient.autoPickArrivalAlphaMul(waypoint);
					int outlineAlpha2 = (int) (outlineAlpha * alphaMul);
					int fillAlpha2 = (int) (fillAlpha * alphaMul);
					if (renderBlocks) {
						if (waypoint.getType() == Waypoint.Type.NORMAL) {
							renderNormalWaypoint(matrices, mc.font, consumers, waypoint, cameraPos, distSq, settings.renderThroughWalls, outlineAlpha2, fillAlpha2, outlineThickness, settings.iconScale);
						} else if (waypoint.getType() == Waypoint.Type.CLUMP) {
							renderClumpWaypoint(matrices, mc.font, consumers, waypointManager, waypoint, cameraPos, distSq, settings.renderThroughWalls, outlineAlpha2, fillAlpha2, outlineThickness, settings.iconScale);
						}
					}
			}

		} finally {
			matrices.popPose();
			if (needsEndBatch && consumers instanceof MultiBufferSource.BufferSource bs) {
				bs.endBatch();
			}
		}
	}

	private static void resetGroupMinDistSq() {
		for (DoubleRef ref : TMP_GROUP_MIN_DIST_SQ.values()) {
			ref.value = Double.POSITIVE_INFINITY;
		}
	}

	private static boolean isPartyLinkWorldDimension(Minecraft mc) {
		if (mc == null || mc.level == null || mc.level.dimension() == null) {
			return true;
		}
		try {
			String active = wWaypointsClient.getActiveDimensionId();
			if ("minecraft:overworld".equals(active)) {
				return true;
			}
		} catch (Throwable ignored) {
		}
		try {
			String raw = mc.level.dimension().identifier().toString();
			if (raw != null) {
				String id = raw.toLowerCase(Locale.ROOT);
				if ("minecraft:overworld".equals(id) || "minecraft:game_world".equals(id) || id.endsWith(":game_world")) {
					return true;
				}
			}
		} catch (Throwable ignored) {
		}
		return mc.level.dimension().equals(Level.OVERWORLD);
	}

	private static void updateGroupMinDistSq(WaypointManager waypointManager, double playerX, double playerY, double playerZ, com.wwaypoints.client.WaypointMenuNavigation.State navState, boolean allowPartyLink) {
		if (waypointManager == null) {
			return;
		}
		for (Waypoint waypoint : waypointManager.getInternal()) {
			if (waypoint == null) continue;
			if (!allowPartyLink && (wWaypointsClient.isPartyLinkManagedWaypoint(waypoint) || wWaypointsClient.isInPartyLinkFolder(waypoint))) {
				continue;
			}
			if (waypoint.getType() != Waypoint.Type.NORMAL && waypoint.getType() != Waypoint.Type.CLUMP) continue;
			if (waypointManager.isHiddenIncludingGroup(waypoint, navState)) continue;
			if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(waypoint.getId())) continue;
			if (!waypoint.getDisplayMode().includesBlock()) continue;
			String groupId = waypointManager.getGroupIdForWaypoint(waypoint.getId());
			if (groupId == null) continue;

			double wx;
			double wy;
			double wz;
			if (waypoint.getType() == Waypoint.Type.CLUMP && waypointManager.clumpAverageInto(waypoint.getId(), TMP_CLUMP_AVG)) {
				wx = TMP_CLUMP_AVG[0] + 0.5;
				wy = TMP_CLUMP_AVG[1] + 1.0;
				wz = TMP_CLUMP_AVG[2] + 0.5;
			} else {
				wx = waypoint.getX() + 0.5;
				wy = waypoint.getY() + 1.0;
				wz = waypoint.getZ() + 0.5;
			}

			double dx = wx - playerX;
			double dy = wy - playerY;
			double dz = wz - playerZ;
			double distSq = dx * dx + dy * dy + dz * dz;

			DoubleRef ref = TMP_GROUP_MIN_DIST_SQ.computeIfAbsent(groupId, k -> new DoubleRef());
			if (distSq < ref.value) {
				ref.value = distSq;
			}
		}
	}

	private static double groupMinDistSq(String groupId) {
		if (groupId == null) return Double.POSITIVE_INFINITY;
		DoubleRef ref = TMP_GROUP_MIN_DIST_SQ.get(groupId);
		return ref != null ? ref.value : Double.POSITIVE_INFINITY;
	}

	private static void withLabelRenderState(Runnable draw) {
		boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		boolean prevDepthMask = glDepthMask();
		int prevSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
		int prevDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
		int prevSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
		int prevDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);

		GpuBufferSlice prevFog = RenderSystem.getShaderFog();
		RenderSystem.setShaderFog(noFogSlice());

		GlStateManager._disableDepthTest();
		GlStateManager._depthMask(false);
		GlStateManager._disableCull();
		GlStateManager._enableBlend();
		GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
		try {
			draw.run();
		} finally {
			GlStateManager._depthMask(prevDepthMask);
			if (prevDepthTest) {
				GlStateManager._enableDepthTest();
			} else {
				GlStateManager._disableDepthTest();
			}
			if (prevCull) {
				GlStateManager._enableCull();
			} else {
				GlStateManager._disableCull();
			}
			if (prevBlend) {
				GlStateManager._enableBlend();
				GlStateManager._blendFuncSeparate(prevSrcRgb, prevDstRgb, prevSrcAlpha, prevDstAlpha);
			} else {
				GlStateManager._disableBlend();
			}

			RenderSystem.setShaderFog(prevFog);
		}
	}

	private static boolean glDepthMask() {
		TMP_GL_BOOL.clear();
		GL11.glGetBooleanv(GL11.GL_DEPTH_WRITEMASK, TMP_GL_BOOL);
		return TMP_GL_BOOL.get(0) != 0;
	}

	private static GpuBufferSlice noFogSlice() {
		GpuBufferSlice cached = NO_FOG_SLICE;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (NO_FOG_SLICE != null) {
				return NO_FOG_SLICE;
			}
			NO_FOG_RENDERER = new FogRenderer();
			NO_FOG_SLICE = NO_FOG_RENDERER.getBuffer(FogRenderer.FogMode.NONE);
			return NO_FOG_SLICE;
		}
	}

	private static final class MainTargetBufferSource implements MultiBufferSource {
		private MultiBufferSource base;

		void begin(MultiBufferSource base) {
			this.base = base;
		}

		void end() {
			this.base = null;
		}

		@Override
		public VertexConsumer getBuffer(RenderType type) {
			return base.getBuffer(forceMainTargetNoCullNoDepthWrite(type));
		}
	}

	private static final class LabelPassRunner implements Runnable {
		private PoseStack matrices;
		private MultiBufferSource consumers;
		private Font font;
		private OrderedSubmitNodeCollector submit;
		private Vec3 cameraPos;
		private List<LabelRequest> labelRequests;
		private Map<LabelRequest, OverlapStyle> overlapStyles;

		void begin(
			PoseStack matrices,
			MultiBufferSource consumers,
			Font font,
			OrderedSubmitNodeCollector submit,
			Vec3 cameraPos,
			List<LabelRequest> labelRequests,
			Map<LabelRequest, OverlapStyle> overlapStyles
		) {
			this.matrices = matrices;
			this.consumers = consumers;
			this.font = font;
			this.submit = submit;
			this.cameraPos = cameraPos;
			this.labelRequests = labelRequests;
			this.overlapStyles = overlapStyles;
		}

		void end() {
			this.matrices = null;
			this.consumers = null;
			this.font = null;
			this.submit = null;
			this.cameraPos = null;
			this.labelRequests = null;
			this.overlapStyles = null;
		}

		@Override
		public void run() {
			for (LabelRequest req : labelRequests) {
				OverlapStyle overlap = overlapStyles.getOrDefault(req, OverlapStyle.NONE);
				renderWaypointLabelAt(
					matrices,
					consumers,
					font,
					submit,
					req.waypoint(),
					req.showDistance(),
					req.throughWalls(),
					cameraPos,
					req.worldX(),
					req.worldY(),
					req.worldZ(),
					req.distSq(),
					req.iconScale(),
					req.alphaMul(),
					overlap
				);
			}
		}
	}

	private static void renderNormalWaypoint(
		PoseStack matrices,
		Font font,
		MultiBufferSource consumers,
		Waypoint waypoint,
		Vec3 cameraPos,
		double distSq,
		boolean throughWalls,
		int outlineAlpha,
		int fillAlpha,
		float outlineThickness,
		float iconScale
	) {
		AABB box = blockAabbCameraRelative(waypoint, cameraPos, 0.002);
		VertexConsumer lineConsumer = throughWalls
			? consumers.getBuffer(xrayLines())
			: consumers.getBuffer(depthLines());
		drawLineBox(matrices, lineConsumer, box, waypoint.getColor(), outlineAlpha, outlineThickness);
		if (fillAlpha > 0) {
			VertexConsumer fillConsumer = throughWalls
				? consumers.getBuffer(xrayFilled())
				: consumers.getBuffer(depthFilled());
			drawFilledBox(matrices, fillConsumer, box, waypoint.getColor(), fillAlpha);
		}
	}

	private static void renderClumpWaypoint(
		PoseStack matrices,
		Font font,
		MultiBufferSource consumers,
		WaypointManager waypointManager,
		Waypoint clump,
		Vec3 cameraPos,
		double distSq,
		boolean throughWalls,
		int outlineAlpha,
		int fillAlpha,
		float outlineThickness,
		float iconScale
	) {
		ClumpData clumpData = waypointManager.getClumpData(clump.getId());
		if (clumpData == null || clumpData.size() == 0) {
			renderNormalWaypoint(matrices, font, consumers, clump, cameraPos, distSq, throughWalls, outlineAlpha, fillAlpha, outlineThickness, iconScale);
			return;
		}

		Set<BlockPos> positions = new HashSet<>(clumpData.getMembersByPos().keySet());
		PoseStack.Pose pose = matrices.last();
		float lineWidth = outlineThickness;
		int rgb = clump.getColor();
		int alpha = outlineAlpha;
		double expand = 0.002;

		if (fillAlpha > 0) {
			VertexConsumer fillConsumer = throughWalls
				? consumers.getBuffer(xrayFilled())
				: consumers.getBuffer(depthFilled());
			for (BlockPos pos : positions) {
				AABB box = blockAabbCameraRelative(pos, cameraPos, expand);
				if (!positions.contains(pos.north())) drawFilledFace(pose, fillConsumer, box, Dir.NORTH, rgb, fillAlpha);
				if (!positions.contains(pos.south())) drawFilledFace(pose, fillConsumer, box, Dir.SOUTH, rgb, fillAlpha);
				if (!positions.contains(pos.west())) drawFilledFace(pose, fillConsumer, box, Dir.WEST, rgb, fillAlpha);
				if (!positions.contains(pos.east())) drawFilledFace(pose, fillConsumer, box, Dir.EAST, rgb, fillAlpha);
				if (!positions.contains(pos.below())) drawFilledFace(pose, fillConsumer, box, Dir.DOWN, rgb, fillAlpha);
				if (!positions.contains(pos.above())) drawFilledFace(pose, fillConsumer, box, Dir.UP, rgb, fillAlpha);
			}
		}

		Map<EdgeKey, EnumSet<Dir>> edges = new HashMap<>();
		for (BlockPos pos : positions) {
			if (!positions.contains(pos.north())) addFaceEdges(pos, Dir.NORTH, edges);
			if (!positions.contains(pos.south())) addFaceEdges(pos, Dir.SOUTH, edges);
			if (!positions.contains(pos.west())) addFaceEdges(pos, Dir.WEST, edges);
			if (!positions.contains(pos.east())) addFaceEdges(pos, Dir.EAST, edges);
			if (!positions.contains(pos.below())) addFaceEdges(pos, Dir.DOWN, edges);
			if (!positions.contains(pos.above())) addFaceEdges(pos, Dir.UP, edges);
		}

		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		// Get the line buffer *after* any fill rendering, otherwise switching buffers ends the previous builder
		// and reusing it will crash with "Not building!".
		VertexConsumer lineConsumer = throughWalls
			? consumers.getBuffer(xrayLines())
			: consumers.getBuffer(depthLines());

		for (Map.Entry<EdgeKey, EnumSet<Dir>> entry : edges.entrySet()) {
			EnumSet<Dir> dirs = entry.getValue();
			if (dirs.size() < 2) {
				continue;
			}

			double offX = 0;
			double offY = 0;
			double offZ = 0;
			for (Dir dir : dirs) {
				offX += dir.dx * expand;
				offY += dir.dy * expand;
				offZ += dir.dz * expand;
			}

			Corner a0 = entry.getKey().a;
			Corner b0 = entry.getKey().b;
			float ax = (float) (a0.x + offX - cameraPos.x);
			float ay = (float) (a0.y + offY - cameraPos.y);
			float az = (float) (a0.z + offZ - cameraPos.z);
			float bx = (float) (b0.x + offX - cameraPos.x);
			float by = (float) (b0.y + offY - cameraPos.y);
			float bz = (float) (b0.z + offZ - cameraPos.z);
			line(pose, lineConsumer, ax, ay, az, bx, by, bz, r, g, b, alpha, lineWidth);
		}

		double[] avg = waypointManager.clumpAverage(clump.getId());
		double iconBaseX = avg != null ? (avg[0] + 0.5) : (clump.getX() + 0.5);
		double iconBaseY = avg != null ? avg[1] : clump.getY();
		double iconBaseZ = avg != null ? (avg[2] + 0.5) : (clump.getZ() + 0.5);
	}

	private record LabelRequest(
		Waypoint waypoint,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		boolean showDistance,
		float alphaMul,
		boolean throughWalls
	) {
	}

	private static void renderWaypointLabelAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		OrderedSubmitNodeCollector submit,
		Waypoint waypoint,
		boolean showDistance,
		boolean throughWalls,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		float alphaMul,
		OverlapStyle overlap
	) {
		if (waypoint == null) {
			return;
		}
		if (alphaMul <= 0.02f) {
			return;
		}
		Waypoint.LabelType labelType = waypoint.getLabelType();
		if (labelType == Waypoint.LabelType.NONE) {
			return;
		}

		double exactDistanceBlocks = 0.0;
		int distanceBlocks = 0;
		String distanceSuffix = null;
		if (showDistance) {
			Minecraft mc = Minecraft.getInstance();
			exactDistanceBlocks = distanceToPlayerDistance(mc, worldX, worldY, worldZ);
			distanceBlocks = (int) Math.round(exactDistanceBlocks);
			distanceSuffix = "[" + formatDistanceCompact(distanceBlocks) + "]";
		}
		float distanceAlphaMul = distanceSuffix != null ? distanceDisplayAlpha(CURRENT_CONFIG, exactDistanceBlocks) : 1.0f;

		if (labelType == Waypoint.LabelType.ICON) {
			if (waypoint.getIconLabelMode() == Waypoint.IconLabelMode.FIRST_LETTER) {
				String letter = firstLetterOrW(waypoint.getName());
				renderFloatingIconLetterAt(matrices, consumers, font, letter, waypoint.getColor(), distanceSuffix, distanceAlphaMul, cameraPos, worldX, worldY, worldZ, distSq, iconScale, alphaMul, overlap, throughWalls);
			} else {
				renderFloatingIconAt(matrices, consumers, font, waypoint.getIconId(), waypoint.getColor(), distanceSuffix, distanceAlphaMul, cameraPos, worldX, worldY, worldZ, distSq, iconScale, alphaMul, overlap, throughWalls);
			}
			return;
		}

		String base = fullNameOrNull(waypoint.getName());
		if (base == null) {
			return;
		}
		renderFloatingTextMarkerAt(matrices, consumers, font, submit, base, distanceSuffix, distanceAlphaMul, waypoint.getColor(), cameraPos, worldX, worldY, worldZ, distSq, iconScale, alphaMul, overlap, throughWalls);
	}

	private static String firstLetterOrW(String name) {
		if (name == null) {
			return "W";
		}
		String trimmed = name.trim();
		if (trimmed.isEmpty()) {
			return "W";
		}
		int cp = trimmed.codePointAt(0);
		return new String(Character.toChars(cp));
	}

	private static float distanceDisplayAlpha(WwConfig cfg, double distanceBlocks) {
		if (cfg == null || cfg.alwaysShowDistance) {
			return 1.0f;
		}
		if (distanceBlocks >= DISTANCE_NEAR_FADE_START_BLOCKS) {
			return 1.0f;
		}
		if (distanceBlocks <= DISTANCE_NEAR_FADE_END_BLOCKS) {
			return 0.0f;
		}
		float fade = (float) ((distanceBlocks - DISTANCE_NEAR_FADE_END_BLOCKS)
			/ (double) (DISTANCE_NEAR_FADE_START_BLOCKS - DISTANCE_NEAR_FADE_END_BLOCKS));
		return Mth.clamp(fade, 0.0f, 1.0f);
	}

	private static String fullNameOrNull(String name) {
		if (name == null) {
			return null;
		}
		String trimmed = name.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	private static double distanceToPlayerDistance(Minecraft mc, double worldX, double worldY, double worldZ) {
		if (mc == null || mc.player == null) {
			return 0.0;
		}
		double dx = worldX - mc.player.getX();
		double dy = worldY - mc.player.getY();
		double dz = worldZ - mc.player.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static String formatDistanceCompact(int meters) {
		int m = Math.max(0, meters);
		if (m < 1000) {
			return m + "m";
		}
		if (m < 10_000) {
			double k = m / 1000.0;
			double rounded = Math.round(k * 10.0) / 10.0;
			if (rounded >= 10.0) {
				return ((int) Math.round(rounded)) + "K";
			}
			return String.format(Locale.ROOT, "%.1fK", rounded);
		}
		if (m < 1_000_000) {
			int k = (m + 500) / 1000;
			return k + "K";
		}
		if (m < 10_000_000) {
			double mm = m / 1_000_000.0;
			double rounded = Math.round(mm * 10.0) / 10.0;
			if (rounded >= 10.0) {
				return ((int) Math.round(rounded)) + "M";
			}
			return String.format(Locale.ROOT, "%.1fM", rounded);
		}
		int mm = (m + 500_000) / 1_000_000;
		return mm + "M";
	}

	private static boolean shouldRenderTextLabels() {
		return true;
	}

	private static boolean shouldRenderBlocks() {
		return true;
	}

	private enum Dir {
		NORTH(0, 0, -1),
		SOUTH(0, 0, 1),
		WEST(-1, 0, 0),
		EAST(1, 0, 0),
		DOWN(0, -1, 0),
		UP(0, 1, 0);

		final int dx;
		final int dy;
		final int dz;

		Dir(int dx, int dy, int dz) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
		}
	}

	private record Corner(int x, int y, int z) {}

	private record EdgeKey(Corner a, Corner b) {}

	private static void addFaceEdges(BlockPos pos, Dir dir, Map<EdgeKey, EnumSet<Dir>> edges) {
		int x0 = pos.getX();
		int y0 = pos.getY();
		int z0 = pos.getZ();
		int x1 = x0 + 1;
		int y1 = y0 + 1;
		int z1 = z0 + 1;

		Corner c1;
		Corner c2;
		Corner c3;
		Corner c4;

		switch (dir) {
			case NORTH -> {
				c1 = new Corner(x0, y0, z0);
				c2 = new Corner(x1, y0, z0);
				c3 = new Corner(x1, y1, z0);
				c4 = new Corner(x0, y1, z0);
			}
			case SOUTH -> {
				c1 = new Corner(x0, y0, z1);
				c2 = new Corner(x1, y0, z1);
				c3 = new Corner(x1, y1, z1);
				c4 = new Corner(x0, y1, z1);
			}
			case WEST -> {
				c1 = new Corner(x0, y0, z0);
				c2 = new Corner(x0, y0, z1);
				c3 = new Corner(x0, y1, z1);
				c4 = new Corner(x0, y1, z0);
			}
			case EAST -> {
				c1 = new Corner(x1, y0, z0);
				c2 = new Corner(x1, y0, z1);
				c3 = new Corner(x1, y1, z1);
				c4 = new Corner(x1, y1, z0);
			}
			case DOWN -> {
				c1 = new Corner(x0, y0, z0);
				c2 = new Corner(x1, y0, z0);
				c3 = new Corner(x1, y0, z1);
				c4 = new Corner(x0, y0, z1);
			}
			case UP -> {
				c1 = new Corner(x0, y1, z0);
				c2 = new Corner(x1, y1, z0);
				c3 = new Corner(x1, y1, z1);
				c4 = new Corner(x0, y1, z1);
			}
			default -> {
				return;
			}
		}

		addEdge(edges, c1, c2, dir);
		addEdge(edges, c2, c3, dir);
		addEdge(edges, c3, c4, dir);
		addEdge(edges, c4, c1, dir);
	}

	private static void addEdge(Map<EdgeKey, EnumSet<Dir>> edges, Corner a, Corner b, Dir dir) {
		Corner aa = a;
		Corner bb = b;
		if (compareCorner(aa, bb) > 0) {
			Corner tmp = aa;
			aa = bb;
			bb = tmp;
		}
		EdgeKey key = new EdgeKey(aa, bb);
		EnumSet<Dir> set = edges.computeIfAbsent(key, k -> EnumSet.noneOf(Dir.class));
		set.add(dir);
	}

	private static int compareCorner(Corner a, Corner b) {
		if (a.x != b.x) return Integer.compare(a.x, b.x);
		if (a.y != b.y) return Integer.compare(a.y, b.y);
		return Integer.compare(a.z, b.z);
	}

	private static void drawFilledFace(PoseStack.Pose pose, VertexConsumer consumer, AABB box, Dir dir, int rgb, int alpha) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		float x0 = (float) box.minX;
		float y0 = (float) box.minY;
		float z0 = (float) box.minZ;
		float x1 = (float) box.maxX;
		float y1 = (float) box.maxY;
		float z1 = (float) box.maxZ;

		switch (dir) {
			case NORTH -> quad(pose, consumer, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, alpha);
			case SOUTH -> quad(pose, consumer, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1, r, g, b, alpha);
			case WEST -> quad(pose, consumer, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, r, g, b, alpha);
			case EAST -> quad(pose, consumer, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, alpha);
			case DOWN -> quad(pose, consumer, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0, r, g, b, alpha);
			case UP -> quad(pose, consumer, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, alpha);
		}
	}

	private static int opacityPercentToAlpha(int percent, int defaultAlpha) {
		if (percent < 0) {
			return defaultAlpha;
		}
		if (percent > 100) {
			percent = 100;
		}
		if (percent == 0) {
			return 0;
		}
		return (int) Math.round((percent / 100.0) * 255.0);
	}

	private static String formatAvg(double[] avg, Waypoint clump) {
		if (avg == null) {
			return clump.getX() + " " + clump.getY() + " " + clump.getZ();
		}
		return String.format(Locale.ROOT, "%.1f %.1f %.1f", avg[0], avg[1], avg[2]);
	}

	private static RenderType xrayLines() {
		RenderType cached = XRAY_LINES;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (XRAY_LINES != null) {
				return XRAY_LINES;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/xray_lines")
				.withVertexShader("core/rendertype_lines")
				.withFragmentShader("core/rendertype_lines")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH, com.mojang.blaze3d.vertex.VertexFormat.Mode.LINES)
				.withDepthTestFunction(CompareOp.ALWAYS_PASS)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			XRAY_LINES = RenderTypeInvoker.wwaypoints$create("wwaypoints_xray_lines", setup);
			return XRAY_LINES;
		}
	}

	private static RenderType xrayFilled() {
		RenderType cached = XRAY_FILLED;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (XRAY_FILLED != null) {
				return XRAY_FILLED;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/xray_filled")
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
				.withDepthTestFunction(CompareOp.LESS_THAN_OR_EQUAL)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			XRAY_FILLED = RenderTypeInvoker.wwaypoints$create("wwaypoints_xray_filled", setup);
			return XRAY_FILLED;
		}
	}

	private static RenderType xrayIconBg() {
		RenderType cached = XRAY_ICON_BG;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (XRAY_ICON_BG != null) {
				return XRAY_ICON_BG;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/xray_icon_bg")
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
				.withDepthTestFunction(CompareOp.ALWAYS_PASS)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			XRAY_ICON_BG = RenderTypeInvoker.wwaypoints$create("wwaypoints_xray_icon_bg", setup);
			return XRAY_ICON_BG;
		}
	}

	private static RenderType depthIconBg() {
		RenderType cached = DEPTH_ICON_BG;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (DEPTH_ICON_BG != null) {
				return DEPTH_ICON_BG;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/depth_icon_bg")
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
				.withDepthTestFunction(CompareOp.ALWAYS_PASS)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			DEPTH_ICON_BG = RenderTypeInvoker.wwaypoints$create("wwaypoints_depth_icon_bg", setup);
			return DEPTH_ICON_BG;
		}
	}

	private static RenderType depthLines() {
		RenderType cached = DEPTH_LINES;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (DEPTH_LINES != null) {
				return DEPTH_LINES;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/depth_lines")
				.withVertexShader("core/rendertype_lines")
				.withFragmentShader("core/rendertype_lines")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH, com.mojang.blaze3d.vertex.VertexFormat.Mode.LINES)
				.withDepthTestFunction(CompareOp.LESS_THAN_OR_EQUAL)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			DEPTH_LINES = RenderTypeInvoker.wwaypoints$create("wwaypoints_depth_lines", setup);
			return DEPTH_LINES;
		}
	}

	private static RenderType depthFilled() {
		RenderType cached = DEPTH_FILLED;
		if (cached != null) {
			return cached;
		}
		synchronized (WaypointWorldRenderer.class) {
			if (DEPTH_FILLED != null) {
				return DEPTH_FILLED;
			}

			RenderPipeline pipeline = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation("wwaypoints/pipeline/depth_filled")
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER)
				.withUniform("Fog", UniformType.UNIFORM_BUFFER)
				.withUniform("Globals", UniformType.UNIFORM_BUFFER)
				.withBlend(BlendFunction.TRANSLUCENT)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
				.withDepthTestFunction(CompareOp.LESS_THAN_OR_EQUAL)
				.withDepthWrite(false)
				.build();

			RenderSetup setup = RenderSetup.builder(pipeline)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.setOutputTarget(OutputTarget.MAIN_TARGET)
				.createRenderSetup();

			DEPTH_FILLED = RenderTypeInvoker.wwaypoints$create("wwaypoints_depth_filled", setup);
			return DEPTH_FILLED;
		}
	}

	private static AABB blockAabbCameraRelative(Waypoint waypoint, Vec3 cameraPos, double expand) {
		return blockAabbCameraRelative(waypoint.getPosition(), cameraPos, expand);
	}

	private static AABB blockAabbWorld(net.minecraft.core.BlockPos pos, double expand) {
		double x0 = pos.getX() - expand;
		double y0 = pos.getY() - expand;
		double z0 = pos.getZ() - expand;
		double x1 = pos.getX() + 1.0 + expand;
		double y1 = pos.getY() + 1.0 + expand;
		double z1 = pos.getZ() + 1.0 + expand;
		return new AABB(x0, y0, z0, x1, y1, z1);
	}

	private static AABB blockAabbLocal(double expand) {
		double x0 = -expand;
		double y0 = -expand;
		double z0 = -expand;
		double x1 = 1.0 + expand;
		double y1 = 1.0 + expand;
		double z1 = 1.0 + expand;
		return new AABB(x0, y0, z0, x1, y1, z1);
	}

	private static AABB blockAabbCameraRelative(net.minecraft.core.BlockPos pos, Vec3 cameraPos, double expand) {
		double x0 = pos.getX() - cameraPos.x - expand;
		double y0 = pos.getY() - cameraPos.y - expand;
		double z0 = pos.getZ() - cameraPos.z - expand;
		double x1 = pos.getX() + 1.0 - cameraPos.x + expand;
		double y1 = pos.getY() + 1.0 - cameraPos.y + expand;
		double z1 = pos.getZ() + 1.0 - cameraPos.z + expand;
		return new AABB(x0, y0, z0, x1, y1, z1);
	}

	private static void drawLineBox(PoseStack matrices, VertexConsumer consumer, AABB box, int rgb, int alpha, float lineWidth) {
		PoseStack.Pose pose = matrices.last();

		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		float x0 = (float) box.minX;
		float y0 = (float) box.minY;
		float z0 = (float) box.minZ;
		float x1 = (float) box.maxX;
		float y1 = (float) box.maxY;
		float z1 = (float) box.maxZ;

		// Bottom
		line(pose, consumer, x0, y0, z0, x1, y0, z0, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y0, z0, x1, y0, z1, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y0, z1, x0, y0, z1, r, g, b, alpha, lineWidth);
		line(pose, consumer, x0, y0, z1, x0, y0, z0, r, g, b, alpha, lineWidth);

		// Top
		line(pose, consumer, x0, y1, z0, x1, y1, z0, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y1, z0, x1, y1, z1, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y1, z1, x0, y1, z1, r, g, b, alpha, lineWidth);
		line(pose, consumer, x0, y1, z1, x0, y1, z0, r, g, b, alpha, lineWidth);

		// Sides
		line(pose, consumer, x0, y0, z0, x0, y1, z0, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y0, z0, x1, y1, z0, r, g, b, alpha, lineWidth);
		line(pose, consumer, x1, y0, z1, x1, y1, z1, r, g, b, alpha, lineWidth);
		line(pose, consumer, x0, y0, z1, x0, y1, z1, r, g, b, alpha, lineWidth);
	}

	private static void line(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x1,
		float y1,
		float z1,
		float x2,
		float y2,
		float z2,
		int r,
		int g,
		int b,
		int a,
		float lineWidth
	) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float dz = z2 - z1;
		float lenSq = dx * dx + dy * dy + dz * dz;
		float invLen = lenSq > 0.0f ? Mth.invSqrt(lenSq) : 1.0f;
		float nx = dx * invLen;
		float ny = dy * invLen;
		float nz = dz * invLen;
		consumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
		consumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(lineWidth);
	}

	private static void drawFilledBox(PoseStack matrices, VertexConsumer consumer, AABB box, int rgb, int alpha) {
		PoseStack.Pose pose = matrices.last();

		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		float x0 = (float) box.minX;
		float y0 = (float) box.minY;
		float z0 = (float) box.minZ;
		float x1 = (float) box.maxX;
		float y1 = (float) box.maxY;
		float z1 = (float) box.maxZ;

		// -Z
		quad(pose, consumer, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, alpha);
		// +Z
		quad(pose, consumer, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1, r, g, b, alpha);
		// -X
		quad(pose, consumer, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, r, g, b, alpha);
		// +X
		quad(pose, consumer, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, alpha);
		// -Y
		quad(pose, consumer, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0, r, g, b, alpha);
		// +Y
		quad(pose, consumer, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, alpha);
	}

	private static void quad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x1,
		float y1,
		float z1,
		float x2,
		float y2,
		float z2,
		float x3,
		float y3,
		float z3,
		float x4,
		float y4,
		float z4,
		int r,
		int g,
		int b,
		int a
	) {
		consumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
		consumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, a);
		consumer.addVertex(pose, x3, y3, z3).setColor(r, g, b, a);
		consumer.addVertex(pose, x4, y4, z4).setColor(r, g, b, a);
	}

	private static void renderFloatingLabel(PoseStack matrices, MultiBufferSource consumers, Font font, Waypoint waypoint, Vec3 cameraPos, float alpha, double distSq) {
		matrices.pushPose();

		double x = waypoint.getX() + 0.5;
		double y = waypoint.getY() + 1.25;
		double z = waypoint.getZ() + 0.5;

		double dx = x - cameraPos.x;
		double dy = y - cameraPos.y;
		double dz = z - cameraPos.z;
		matrices.translate(dx, dy, dz);
		matrices.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
		matrices.mulPose(LABEL_FACING_ROTATION);

		float distance = (float) Math.sqrt(distSq);
		float scale = 0.035f * Math.min(3.0f, Math.max(1.0f, distance / 64.0f));
		matrices.scale(scale, scale, scale);

		String name = waypoint.getName() != null ? waypoint.getName().trim() : "";
		String text = name.isEmpty()
			? (waypoint.getX() + " " + waypoint.getY() + " " + waypoint.getZ())
			: name;
		int width = font.width(text);

		int base = waypoint.getColor() & 0xFFFFFF;
		int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
		int argb = (a << 24) | base;
		int bg = (Mth.clamp((int) (alpha * 170.0f), 0, 170) << 24);

		Matrix4f pose = matrices.last().pose();
		float textX = -width / 2.0f;
		font.drawInBatch(text, textX, 0.0f, argb, false, pose, consumers, Font.DisplayMode.POLYGON_OFFSET, bg, FULL_BRIGHT);

		matrices.popPose();
	}

	private static void renderFloatingLabelAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		String text,
		int rgb,
		String iconId,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		float alpha,
		double distSq
	) {
		matrices.pushPose();

		double dx = worldX - cameraPos.x;
		double dy = worldY - cameraPos.y;
		double dz = worldZ - cameraPos.z;
		matrices.translate(dx, dy, dz);
		matrices.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
		matrices.mulPose(LABEL_FACING_ROTATION);

		float distance = (float) Math.sqrt(distSq);
		float scale = 0.035f * Math.min(3.0f, Math.max(1.0f, distance / 64.0f));
		matrices.scale(scale, scale, scale);

		int width = font.width(text);

		int base = rgb & 0xFFFFFF;
		int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
		int argb = (a << 24) | base;
		int bg = (Mth.clamp((int) (alpha * 170.0f), 0, 170) << 24);

		Matrix4f pose = matrices.last().pose();
		float textX = -width / 2.0f;
		font.drawInBatch(text, textX, 0.0f, argb, false, pose, consumers, Font.DisplayMode.POLYGON_OFFSET, bg, FULL_BRIGHT);

		matrices.popPose();
	}

	private static void renderFloatingIconAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		String iconId,
		int labelRgb,
		String distanceSuffix,
		float distanceAlphaMul,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		float alphaMul,
		OverlapStyle overlap,
		boolean throughWalls
	) {
		ItemStack stack = WaypointIcons.stack(iconId);
		if (stack.isEmpty()) {
			return;
		}
		renderFloatingIconAt(matrices, consumers, font, stack, null, labelRgb, distanceSuffix, distanceAlphaMul, cameraPos, worldX, worldY, worldZ, distSq, iconScale, alphaMul, overlap, throughWalls);
	}

	private static void renderFloatingIconLetterAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		String iconLetter,
		int labelRgb,
		String distanceSuffix,
		float distanceAlphaMul,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		float alphaMul,
		OverlapStyle overlap,
		boolean throughWalls
	) {
		renderFloatingIconAt(matrices, consumers, font, ItemStack.EMPTY, iconLetter, labelRgb, distanceSuffix, distanceAlphaMul, cameraPos, worldX, worldY, worldZ, distSq, iconScale, alphaMul, overlap, throughWalls);
	}

	private static void renderFloatingIconAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		ItemStack stack,
		String iconLetter,
		int labelRgb,
		String distanceSuffix,
		float distanceAlphaMul,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		float alphaMul,
		OverlapStyle overlap,
		boolean throughWalls
	) {
		boolean renderItem = stack != null && !stack.isEmpty();
		boolean renderLetter = iconLetter != null && !iconLetter.isBlank();
		if (!renderItem && !renderLetter) {
			return;
		}
		matrices.pushPose();
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			matrices.popPose();
			return;
		}
		if (alphaMul <= 0.02f) {
			matrices.popPose();
			return;
		}
		WwConfig cfg = CURRENT_CONFIG;
		if (cfg == null) {
			matrices.popPose();
			return;
		}

		LabelRenderSettings labelSettings = LabelRenderSettings.fromConfig(cfg);
		RenderType bgType = throughWalls ? xrayIconBg() : depthIconBg();
		double iconY = worldY + labelSettings.eyeOffset;
		double dx = worldX - cameraPos.x;
		double dy = iconY - cameraPos.y;
		double dz = worldZ - cameraPos.z;
		matrices.translate(dx, dy, dz);

		applyBillboard(matrices, mc.gameRenderer.getMainCamera(), labelSettings);
		matrices.mulPose(LABEL_FACING_ROTATION);

		float distance = (float) Math.sqrt(distSq);
		float iconLabelScaleMul = renderItem ? 0.75f : 1.0f;
		float desiredPx = Math.max(8.0f, labelSettings.contentSizePixels)
			* Mth.clamp(iconScale * iconLabelScaleMul, 0.05f, 20.0f)
			* overlap.scaleMul;

		float unitsPerPixel = labelSettings.unitsPerPixel(mc, distance);
		float billboardScale = unitsPerPixel * desiredPx;
		matrices.scale(billboardScale, billboardScale, billboardScale);

		float padPx = Math.max(0.0f, labelSettings.bgPadPx + overlap.extraBgPadPx);
		float padUnits = desiredPx <= 0.0001f ? 0.0f : (padPx / desiredPx);
		boolean hasDistance = distanceSuffix != null && !distanceSuffix.isBlank() && font != null && distanceAlphaMul > 0.0f;
		// Gap is in "icon units" (1.0 = icon box height). Use a fixed pixel gap so spacing stays stable across scales.
		float gapUnits = (!hasDistance || desiredPx <= 0.0001f) ? 0.0f : (4.0f / desiredPx);
		float textScaleUnits = font != null ? (1.0f / Math.max(1.0f, (float) font.lineHeight)) : 0.0f;
		// Distance is secondary metadata in Icon label mode; render it at ~50% of the icon label font size.
		float distanceTextScaleUnits = textScaleUnits * 0.5f;
		float distWidthUnits = 0.0f;
		float distContentH = 0.0f;
		float distPadUnits = padUnits;
		if (hasDistance) {
			distWidthUnits = font.width(distanceSuffix) * distanceTextScaleUnits;
			distContentH = (float) font.lineHeight * distanceTextScaleUnits;
			// Smaller padding for the smaller distance row.
			distPadUnits = padUnits * 0.6f;
		}
		float iconContentH = 1.0f;
		float iconH = iconContentH + padUnits * 2.0f;
		float distH = hasDistance ? (distContentH + distPadUnits * 2.0f) : 0.0f;
		float stackH = hasDistance ? (iconH + gapUnits + distH) : iconH;

		// Note: the icon label applies LABEL_FACING_ROTATION (Z 180deg), which flips vertical direction.
		// Compute in "up-positive" space, then apply a single flip so on-screen layout is correct.
		float iconCenterYUp = hasDistance ? ((stackH / 2.0f) - (iconH / 2.0f)) : 0.0f;
		float distCenterYUp = hasDistance ? (-(stackH / 2.0f) + (distH / 2.0f)) : 0.0f;
		float yFlip = -1.0f;
		float iconCenterY = iconCenterYUp * yFlip;
		float distCenterY = distCenterYUp * yFlip;

		float iconBgHalfX = 0.5f + padUnits;
		float iconBgHalfY = iconH / 2.0f;
		float distBgHalfX = hasDistance ? (distWidthUnits / 2.0f + distPadUnits) : 0.0f;
		float distBgHalfY = hasDistance ? (distH / 2.0f) : 0.0f;
		float zBg = LABEL_BG_Z;

		int bgAlpha = Mth.clamp(Math.round(labelSettings.bgAlpha * alphaMul), 0, 255);
		if (overlap.bgAlphaOverride >= 0) {
			bgAlpha = Mth.clamp(Math.round(overlap.bgAlphaOverride * alphaMul), 0, 255);
		}
		if (bgAlpha > 0) {
			int bgBase = labelSettings.colorLabels ? (labelRgb & 0xFFFFFF) : 0x000000;
			int r = (bgBase >> 16) & 0xFF;
			int g = (bgBase >> 8) & 0xFF;
			int b = bgBase & 0xFF;
			VertexConsumer bgConsumer = consumers.getBuffer(bgType);
			PoseStack.Pose pose = matrices.last();
			quad(pose, bgConsumer, -iconBgHalfX, iconCenterY - iconBgHalfY, zBg, iconBgHalfX, iconCenterY - iconBgHalfY, zBg, iconBgHalfX, iconCenterY + iconBgHalfY, zBg, -iconBgHalfX, iconCenterY + iconBgHalfY, zBg, r, g, b, bgAlpha);
			if (hasDistance) {
				int distBgAlpha = Mth.clamp(Math.round(bgAlpha * distanceAlphaMul), 0, 255);
				if (distBgAlpha > 0) {
					quad(pose, bgConsumer, -distBgHalfX, distCenterY - distBgHalfY, zBg, distBgHalfX, distCenterY - distBgHalfY, zBg, distBgHalfX, distCenterY + distBgHalfY, zBg, -distBgHalfX, distCenterY + distBgHalfY, zBg, r, g, b, distBgAlpha);
				}
			}
		}
		if (overlap.backDimAlpha > 0) {
			int dim = Mth.clamp(Math.round(overlap.backDimAlpha * alphaMul), 0, 255);
			if (dim > 0) {
				VertexConsumer dimConsumer = consumers.getBuffer(bgType);
				PoseStack.Pose pose = matrices.last();
				float dimHalfX = Math.max(iconBgHalfX, distBgHalfX);
				float dimHalfY = stackH / 2.0f;
				quad(pose, dimConsumer, -dimHalfX, -dimHalfY, LABEL_DIM_Z, dimHalfX, -dimHalfY, LABEL_DIM_Z, dimHalfX, dimHalfY, LABEL_DIM_Z, -dimHalfX, dimHalfY, LABEL_DIM_Z, 0, 0, 0, dim);
			}
		}
		// Ensure the background quad can't be reordered above distance text by RenderType batching.
		if (consumers instanceof MultiBufferSource.BufferSource bs) {
			bs.endBatch(bgType);
		}

		if (renderItem) {
			TrackingItemStackRenderState renderState = TMP_TRACKING_ITEM_STATE;
			ItemOwner owner = mc.player;
			mc.getItemModelResolver().updateForTopItem(renderState, stack, labelSettings.itemDisplayContext, mc.level, owner, 0);

			matrices.pushPose();
			matrices.translate(0.0f, iconCenterY, LABEL_ICON_Z);
			// Fix item label orientation (items were flipped by default). Do NOT apply this to text labels.
			matrices.mulPose(ITEM_LABEL_ROTATION);
			TMP_ITEM_SUBMIT.begin(consumers, alphaMul, throughWalls);
			renderState.submit(matrices, TMP_ITEM_SUBMIT, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			matrices.popPose();
		} else if (renderLetter && font != null) {
			int a = Mth.clamp(Math.round(255.0f * alphaMul), 0, 255);
			int argb = (a << 24) | 0xFFFFFF;
			int shadowArgb = computeShadowArgb(labelSettings, labelRgb, a);
			float widthPx = font.width(iconLetter);

			matrices.pushPose();
			matrices.translate(0.0f, iconCenterY, 0.0f);
			float x = -widthPx / 2.0f;
			float y = -font.lineHeight / 2.0f;
			drawLabelText(font, matrices, consumers, iconLetter, x, y, argb, shadowArgb, 1.0f, textScaleUnits, LABEL_SHADOW_Z, LABEL_TEXT_Z);
			matrices.popPose();
		}

		if (hasDistance && font != null) {
			int a = Mth.clamp(Math.round(255.0f * alphaMul * distanceAlphaMul), 0, 255);
			int argb = (a << 24) | 0xFFFFFF;
			int shadowArgb = computeShadowArgb(labelSettings, labelRgb, a);
			float widthPx = font.width(distanceSuffix);
			matrices.pushPose();
			matrices.translate(0.0f, distCenterY, 0.0f);
			float x = -widthPx / 2.0f;
			float y = -font.lineHeight / 2.0f;
			drawLabelText(font, matrices, consumers, distanceSuffix, x, y, argb, shadowArgb, 1.0f, distanceTextScaleUnits, LABEL_SHADOW_Z, LABEL_DIST_Z);
			matrices.popPose();
		}

		matrices.popPose();
	}

	private static void renderFloatingTextMarkerAt(
		PoseStack matrices,
		MultiBufferSource consumers,
		Font font,
		OrderedSubmitNodeCollector submit,
		String text,
		String distanceSuffix,
		float distanceAlphaMul,
		int labelRgb,
		Vec3 cameraPos,
		double worldX,
		double worldY,
		double worldZ,
		double distSq,
		float iconScale,
		float alphaMul,
		OverlapStyle overlap,
		boolean throughWalls
	) {
		if (alphaMul <= 0.02f) {
			return;
		}
		matrices.pushPose();
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			matrices.popPose();
			return;
		}
		WwConfig cfg = CURRENT_CONFIG;
		if (cfg == null) {
			matrices.popPose();
			return;
		}

		LabelRenderSettings labelSettings = LabelRenderSettings.fromConfig(cfg);
		RenderType bgType = throughWalls ? xrayIconBg() : depthIconBg();
		double iconY = worldY + labelSettings.eyeOffset;
		double dx = worldX - cameraPos.x;
		double dy = iconY - cameraPos.y;
		double dz = worldZ - cameraPos.z;
		matrices.translate(dx, dy, dz);

		applyBillboard(matrices, mc.gameRenderer.getMainCamera(), labelSettings);
		matrices.mulPose(LABEL_FACING_ROTATION);

		float distance = (float) Math.sqrt(distSq);
		float unitsPerPixel = labelSettings.unitsPerPixel(mc, distance);

		float padPx = Math.max(0.0f, labelSettings.bgPadPx + overlap.extraBgPadPx);
		float desiredPx = Math.max(8.0f, labelSettings.contentSizePixels) * Mth.clamp(iconScale, 0.05f, 20.0f) * overlap.scaleMul;

		// Pixel-space billboard (1 unit = 1px at this distance).
		matrices.scale(unitsPerPixel, unitsPerPixel, unitsPerPixel);

		String baseText = (text == null) ? "" : text.trim();
		if (baseText.isEmpty()) {
			baseText = "w";
		}
		String suffixText = distanceSuffix != null ? distanceSuffix.trim() : "";
		boolean hasDistanceSuffix = !suffixText.isEmpty() && distanceAlphaMul > 0.0f;
		float fontScale = desiredPx / Math.max(1.0f, (float) font.lineHeight);
		float baseWidthPx = font.width(baseText) * fontScale;
		float suffixWidthPx = hasDistanceSuffix ? font.width(" " + suffixText) * fontScale : 0.0f;
		float textWidthPx = baseWidthPx + suffixWidthPx;
		float contentHalfWidthPx = Math.max(desiredPx / 2.0f, textWidthPx / 2.0f);
		float bgHalfX = contentHalfWidthPx + padPx;
		float bgHalfY = desiredPx / 2.0f + padPx;
		float zBg = LABEL_BG_Z;

		int bgAlpha = Mth.clamp(Math.round(labelSettings.bgAlpha * alphaMul), 0, 255);
		if (overlap.bgAlphaOverride >= 0) {
			bgAlpha = Mth.clamp(Math.round(overlap.bgAlphaOverride * alphaMul), 0, 255);
		}
		if (bgAlpha > 0) {
			int bgBase = labelSettings.colorLabels ? (labelRgb & 0xFFFFFF) : 0x000000;
			int r = (bgBase >> 16) & 0xFF;
			int g = (bgBase >> 8) & 0xFF;
			int b = bgBase & 0xFF;
			VertexConsumer bgConsumer = consumers.getBuffer(bgType);
			PoseStack.Pose pose = matrices.last();
			quad(pose, bgConsumer, -bgHalfX, -bgHalfY, zBg, bgHalfX, -bgHalfY, zBg, bgHalfX, bgHalfY, zBg, -bgHalfX, bgHalfY, zBg, r, g, b, bgAlpha);
		}

		// Apply overlap dimming BEFORE drawing text. (If we leave this in the same render type as the bg,
		// we can flush the bg layer first so it never renders on top of the text.)
			if (overlap.backDimAlpha > 0) {
				int dim = Mth.clamp(Math.round(overlap.backDimAlpha * alphaMul), 0, 255);
				if (dim > 0) {
					VertexConsumer dimConsumer = consumers.getBuffer(bgType);
					PoseStack.Pose pose2 = matrices.last();
					quad(pose2, dimConsumer, -bgHalfX, -bgHalfY, LABEL_DIM_Z, bgHalfX, -bgHalfY, LABEL_DIM_Z, bgHalfX, bgHalfY, LABEL_DIM_Z, -bgHalfX, bgHalfY, LABEL_DIM_Z, 0, 0, 0, dim);
				}
			}

			// If we're using a BufferSource, flush the bg render type now so it cannot cover the text
			// later due to RenderType ordering.
			if (consumers instanceof MultiBufferSource.BufferSource bs) {
				bs.endBatch(bgType);
			}

			int a = Mth.clamp(Math.round(255.0f * alphaMul), 0, 255);
			int argb = (a << 24) | 0xFFFFFF;
			int suffixAlpha = hasDistanceSuffix ? Mth.clamp(Math.round(255.0f * alphaMul * distanceAlphaMul), 0, 255) : a;
			int suffixArgb = (suffixAlpha << 24) | 0xFFFFFF;
			float x = -textWidthPx / (2.0f * fontScale);
			float y = -font.lineHeight / 2.0f;
			float shadowOffset = fontScale <= 0.000001f ? 1.0f : (1.0f / fontScale);
			int shadowArgb = computeShadowArgb(labelSettings, labelRgb, a);
			int suffixShadowArgb = computeShadowArgb(labelSettings, labelRgb, suffixAlpha);

			drawLabelText(font, matrices, consumers, baseText, x, y, argb, shadowArgb, shadowOffset, fontScale, LABEL_SHADOW_Z, LABEL_TEXT_Z);
			if (hasDistanceSuffix) {
				float suffixX = x + (baseWidthPx / fontScale);
				drawLabelText(font, matrices, consumers, " " + suffixText, suffixX, y, suffixArgb, suffixShadowArgb, shadowOffset, fontScale, LABEL_SHADOW_Z, LABEL_TEXT_Z);
			}

			matrices.popPose();
		}

		private static void drawLabelText(
			Font font,
			PoseStack matrices,
			MultiBufferSource consumers,
			String text,
			float x,
			float y,
			int argb,
			int shadowArgb,
			float shadowOffset,
			float fontScale,
			float zShadow,
			float zText
		) {
			if (font == null || text == null || text.isEmpty()) {
				return;
			}

			TMP_MAIN_TARGET_SOURCE.begin(consumers);
			MultiBufferSource out = TMP_MAIN_TARGET_SOURCE;
			float scale = fontScale <= 0.000001f ? 1.0f : fontScale;

			if (((shadowArgb >>> 24) & 0xFF) != 0) {
				matrices.pushPose();
				matrices.scale(scale, scale, scale);
				matrices.translate(0.0f, 0.0f, zShadow);
				Matrix4f shadowPose = matrices.last().pose();
				font.drawInBatch(text, x + shadowOffset, y + shadowOffset, shadowArgb, false, shadowPose, out, Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
				matrices.popPose();
			}

			matrices.pushPose();
			matrices.scale(scale, scale, scale);
			matrices.translate(0.0f, 0.0f, zText);
			Matrix4f pose = matrices.last().pose();
			font.drawInBatch(text, x, y, argb, false, pose, out, Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
			matrices.popPose();
			TMP_MAIN_TARGET_SOURCE.end();
		}

		private static int computeShadowArgb(LabelRenderSettings settings, int waypointRgb, int textAlpha) {
			WwConfig cfg = CURRENT_CONFIG;
			boolean enabled = cfg == null || cfg.labelTextShadow == null || cfg.labelTextShadow;
			if (!enabled) {
				return 0;
			}
			float opacityMul = cfg != null ? (Mth.clamp(cfg.labelTextShadowOpacityPercent, 0, 100) / 100.0f) : 0.70f;
			int a = Mth.clamp(Math.round(textAlpha * opacityMul), 0, 255);
			if (a <= 0) {
				return 0;
			}
			if (settings != null && settings.colorLabels) {
				float mul = cfg != null ? Mth.clamp(cfg.labelTextShadowDarkenMul, 0.05f, 1.0f) : 0.30f;
				int rgb = darkenRgb(waypointRgb & 0xFFFFFF, mul);
				return (a << 24) | rgb;
			}
			return (a << 24) | 0x000000;
		}

		private static int darkenRgb(int rgb, float mul) {
			int r = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * mul), 0, 255);
			int g = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * mul), 0, 255);
			int b = Mth.clamp(Math.round((rgb & 0xFF) * mul), 0, 255);
			return (r << 16) | (g << 8) | b;
		}

	private static void applyBillboard(PoseStack matrices, net.minecraft.client.Camera camera, LabelRenderSettings settings) {
		if (settings.billboardMode == WwConfig.LabelBillboardMode.CAMERA) {
			matrices.mulPose(camera.rotation());
		}
		if (settings.yawOffsetDeg != 0.0f) {
			matrices.mulPose(new Quaternionf().rotationY(settings.yawOffsetDeg * Mth.DEG_TO_RAD));
		}
		if (settings.pitchOffsetDeg != 0.0f) {
			matrices.mulPose(new Quaternionf().rotationX(settings.pitchOffsetDeg * Mth.DEG_TO_RAD));
		}
	}

	private static final class LabelRenderSettings {
		final boolean useFovUnitsPerPixel;
		final boolean ignoreFov;
		final float ignoreFovBaselineDeg;
		final float eyeOffset;
		final float contentSizePixels;
		final float bgPadPx;
		final int bgAlpha;
		final boolean colorLabels;
		final boolean useConjugateRotation;
		final WwConfig.LabelBillboardMode billboardMode;
		final float yawOffsetDeg;
		final float pitchOffsetDeg;
		final boolean scaleWithDistance;
		final float baseScale;
		final float scaleMin;
		final float scaleMax;
		final float distanceMin;
		final float distanceMax;
		final float distanceExponent;
		final ItemDisplayContext itemDisplayContext;

		private LabelRenderSettings(
			boolean useFovUnitsPerPixel,
			boolean ignoreFov,
			float ignoreFovBaselineDeg,
			float eyeOffset,
			float contentSizePixels,
			float bgPadPx,
			int bgAlpha,
			boolean colorLabels,
			boolean useConjugateRotation,
			WwConfig.LabelBillboardMode billboardMode,
			float yawOffsetDeg,
			float pitchOffsetDeg,
			boolean scaleWithDistance,
			float baseScale,
			float scaleMin,
			float scaleMax,
			float distanceMin,
			float distanceMax,
			float distanceExponent,
			ItemDisplayContext itemDisplayContext
		) {
			this.useFovUnitsPerPixel = useFovUnitsPerPixel;
			this.ignoreFov = ignoreFov;
			this.ignoreFovBaselineDeg = ignoreFovBaselineDeg;
			this.eyeOffset = eyeOffset;
			this.contentSizePixels = contentSizePixels;
			this.bgPadPx = bgPadPx;
			this.bgAlpha = bgAlpha;
			this.colorLabels = colorLabels;
			this.useConjugateRotation = useConjugateRotation;
			this.billboardMode = billboardMode;
			this.yawOffsetDeg = yawOffsetDeg;
			this.pitchOffsetDeg = pitchOffsetDeg;
			this.scaleWithDistance = scaleWithDistance;
			this.baseScale = baseScale;
			this.scaleMin = scaleMin;
			this.scaleMax = scaleMax;
			this.distanceMin = distanceMin;
			this.distanceMax = distanceMax;
			this.distanceExponent = distanceExponent;
			this.itemDisplayContext = itemDisplayContext;
		}

		static LabelRenderSettings fromConfig(WwConfig cfg) {
			if (cfg == null) {
				return new LabelRenderSettings(
					true,
					false,
					70.0f,
					ICON_EYE_OFFSET,
					ICON_SIZE_PIXELS,
					ICON_BG_PAD,
					140,
					false,
					false,
					WwConfig.LabelBillboardMode.CAMERA,
					0.0f,
					0.0f,
					true,
					ICON_BASE_SCALE,
					0.0f,
					0.0f,
					1.0f,
					512.0f,
					1.0f,
					ItemDisplayContext.GUI
				);
			}

			// Debug Labels is an "unlock advanced editing" switch and does not affect rendering.
			int bgAlpha = opacityPercentToAlpha(Mth.clamp(cfg.labelOpacityPercent, 0, 100), 255);
			return new LabelRenderSettings(
				true,
				cfg.ignoreFov,
				cfg.ignoreFovBaselineDeg,
				cfg.labelEyeOffset,
					31.0f,
				Math.max(0.0f, cfg.labelBgPad),
				bgAlpha,
				cfg.colorLabels,
				false,
				WwConfig.LabelBillboardMode.CAMERA,
				0.0f,
				0.0f,
				true,
				ICON_BASE_SCALE,
				0.0f,
				0.0f,
				1.0f,
				512.0f,
				1.0f,
				ItemDisplayContext.GUI
			);
		}

		float unitsPerPixel(Minecraft mc, float distance) {
			if (useFovUnitsPerPixel) {
				int screenH = mc != null ? mc.getWindow().getHeight() : 0;
				float fovDeg = mc != null ? (float) mc.options.fov().get() : 70.0f;
				if (ignoreFov) {
					float baseline = ignoreFovBaselineDeg;
					if (baseline > 0.01f) {
						fovDeg = baseline;
					}
				}
				float d = clampScaleDistance(distance);
				return (float) (2.0 * Math.tan((fovDeg * Mth.DEG_TO_RAD) / 2.0) * d / Math.max(1, screenH));
			}

			float d = distance;
			if (distanceMin > 0.0f) {
				d = Math.max(distanceMin, d);
			}

			float units = Math.max(0.0000001f, baseScale);
			if (scaleWithDistance) {
				units *= (float) Math.pow(d, Math.max(0.0f, distanceExponent));
			}
			if (scaleMin > 0.0f) {
				units = Math.max(scaleMin, units);
			}
			if (scaleMax > 0.0f) {
				units = Math.min(scaleMax, units);
			}
			return units;
		}

		private static float clampScaleDistance(float distance) {
			float d = Math.max(0.001f, distance);
			if (d <= LABEL_SCALE_GROW_START) {
				return d;
			}
			if (d >= LABEL_SCALE_GROW_END) {
				return LABEL_SCALE_GROW_END;
			}
			float t = (d - LABEL_SCALE_GROW_START) / (LABEL_SCALE_GROW_END - LABEL_SCALE_GROW_START);
			float s = t * t * (3.0f - 2.0f * t); // smoothstep
			return LABEL_SCALE_GROW_START + (LABEL_SCALE_GROW_END - LABEL_SCALE_GROW_START) * s;
		}
	}

	private record OverlapStyle(float scaleMul, float extraBgPadPx, int bgAlphaOverride, int backDimAlpha) {
		static final OverlapStyle NONE = new OverlapStyle(1.0f, 0.0f, -1, 0);
	}

	private static Map<LabelRequest, OverlapStyle> computeOverlapStyles(List<LabelRequest> labelRequests, double eyeX, double eyeY, double eyeZ) {
		WwConfig cfg = CURRENT_CONFIG;
		if (cfg == null || labelRequests.size() < 2) {
			return java.util.Collections.emptyMap();
		}

		LabelRenderSettings labelSettings = LabelRenderSettings.fromConfig(cfg);
		Minecraft mc = Minecraft.getInstance();
		Font font = mc != null ? mc.font : null;

		List<Vec3> dirs = new ArrayList<>(labelRequests.size());
		List<Float> distances = new ArrayList<>(labelRequests.size());
		List<Float> theta = new ArrayList<>(labelRequests.size());

		for (LabelRequest req : labelRequests) {
			double lx = req.worldX() - eyeX;
			double ly = (req.worldY() + labelSettings.eyeOffset) - eyeY;
			double lz = req.worldZ() - eyeZ;
			double dist = Math.sqrt(lx * lx + ly * ly + lz * lz);
			if (dist < 0.0001) {
				dist = 0.0001;
			}
			float d = (float) dist;
			distances.add(d);
			Vec3 dir = new Vec3(lx / dist, ly / dist, lz / dist);
			dirs.add(dir);

			float unitsPerPx = labelSettings.unitsPerPixel(mc, d);
			float contentPx = Math.max(8.0f, labelSettings.contentSizePixels) * Mth.clamp(req.iconScale(), 0.05f, 20.0f);
			float halfContentW = contentPx / 2.0f;
			float halfContentH = contentPx / 2.0f;

			Waypoint wp = req.waypoint();
			boolean showDistanceForReq = req.showDistance();
			if (wp != null && font != null) {
				Waypoint.LabelType type = wp.getLabelType();
				if (type == Waypoint.LabelType.TEXT) {
					String labelText = fullNameOrNull(wp.getName());
					if (labelText == null) {
						continue;
					}
					if (showDistanceForReq) {
						int blocks = (int) Math.round(distanceToPlayerDistance(mc, req.worldX(), req.worldY(), req.worldZ()));
						labelText = labelText + " [" + blocks + "m]";
					}
					float fontScale = contentPx / Math.max(1.0f, (float) font.lineHeight);
					float textWidthPx = font.width(labelText) * fontScale;
					halfContentW = Math.max(halfContentW, textWidthPx / 2.0f);
				} else if (type == Waypoint.LabelType.ICON && showDistanceForReq) {
					int blocks = (int) Math.round(distanceToPlayerDistance(mc, req.worldX(), req.worldY(), req.worldZ()));
					String suffix = "[" + formatDistanceCompact(blocks) + "]";
					float fontScale = contentPx / Math.max(1.0f, (float) font.lineHeight);
					float distScale = 0.5f;
					float textWidthPx = font.width(suffix) * (fontScale * distScale);
					float gapPx = 4.0f;
					float totalHeightPx = contentPx + gapPx + (contentPx * distScale);
					halfContentW = Math.max(halfContentW, Math.max(contentPx, textWidthPx) / 2.0f);
					halfContentH = Math.max(halfContentH, totalHeightPx / 2.0f);
				}
			}

			float halfWpx = halfContentW + labelSettings.bgPadPx;
			float halfHpx = halfContentH + labelSettings.bgPadPx;
			float radiusWorld = unitsPerPx * Math.max(halfWpx, halfHpx);
			theta.add(radiusWorld / d);
		}

		boolean[] isBack = new boolean[labelRequests.size()];
		boolean[] isFront = new boolean[labelRequests.size()];

		// We render far->near; treat "front" as closer. Scan front labels and mark back labels behind them.
		for (int frontIdx = labelRequests.size() - 1; frontIdx >= 0; frontIdx--) {
			Vec3 frontDir = dirs.get(frontIdx);
			float frontTheta = theta.get(frontIdx);
			float frontDist = distances.get(frontIdx);

			for (int backIdx = frontIdx - 1; backIdx >= 0; backIdx--) {
				float backDist = distances.get(backIdx);
				if (backDist <= frontDist) {
					continue;
				}
				Vec3 backDir = dirs.get(backIdx);
				double dot = frontDir.dot(backDir);
				if (dot <= 0.0) {
					continue;
				}
				float totalTheta = frontTheta + theta.get(backIdx);
				if (totalTheta <= 0.0f) {
					continue;
				}
				double cos = Math.cos(Math.min(totalTheta, Math.PI / 2.0));
				if (dot > cos) {
					isBack[backIdx] = true;
					isFront[frontIdx] = true;
				}
			}
		}

		Map<LabelRequest, OverlapStyle> out = new IdentityHashMap<>();
		for (int i = 0; i < labelRequests.size(); i++) {
			if (!isBack[i] && !isFront[i]) {
				continue;
			}
			if (isFront[i]) {
				out.put(labelRequests.get(i), new OverlapStyle(
					1.0f,
					Math.max(0.0f, cfg.debugLabelOverlapFrontBgPad),
					Mth.clamp(cfg.debugLabelOverlapFrontBgOpacity, 0, 255),
					0
				));
			} else {
				out.put(labelRequests.get(i), new OverlapStyle(
					Mth.clamp(cfg.debugLabelOverlapBackScale, 0.05f, 2.0f),
					0.0f,
					Mth.clamp(cfg.debugLabelOverlapBackBgOpacity, 0, 255),
					Mth.clamp(cfg.debugLabelOverlapBackDimAlpha, 0, 255)
				));
			}
		}

		return out;
	}

	private static RenderType xrayItemRenderType(RenderType base, Identifier atlas) {
		if (atlas == null) {
			atlas = TextureAtlas.LOCATION_ITEMS;
		}
		Map<Identifier, RenderType> byAtlas = ITEM_XRAY_TYPES.computeIfAbsent(base, k -> new HashMap<>());
		RenderType cached = byAtlas.get(atlas);
		if (cached != null) {
			return cached;
		}

		RenderPipeline basePipeline = base.pipeline();
		Identifier baseId = basePipeline.getLocation();
		String basePath = baseId != null ? baseId.getPath().replace('/', '_') : "unknown";
		String atlasPath = atlas.getPath().replace('/', '_');

		PipelineBuilderCompat builder = pipelineBuilder(new RenderPipeline.Snippet[0])
			.withLocation("wwaypoints/pipeline/item_xray_" + basePath + "_" + atlasPath)
			.withVertexShader(basePipeline.getVertexShader())
			.withFragmentShader(basePipeline.getFragmentShader())
			.withVertexFormat(basePipeline.getVertexFormat(), basePipeline.getVertexFormatMode())
			.withDepthTestFunction(CompareOp.ALWAYS_PASS)
			.withDepthWrite(false)
			.withCull(false)
			.withPolygonMode(basePipeline.getPolygonMode())
			.withColorLogic(colorLogic(basePipeline))
			.withColorWrite(writeColor(basePipeline), writeAlpha(basePipeline))
			.withDepthBias(depthBiasScaleFactor(basePipeline), depthBiasConstant(basePipeline));

		// Always enable blending so label item icons can fade smoothly via vertex alpha.
		blendFunction(basePipeline).ifPresentOrElse(builder::withBlend, () -> builder.withBlend(BlendFunction.TRANSLUCENT));

		ShaderDefines defines = basePipeline.getShaderDefines();
		if (defines != null && !defines.isEmpty()) {
			for (String flag : defines.flags()) {
				builder.withShaderDefine(flag);
			}
			for (Map.Entry<String, String> entry : defines.values().entrySet()) {
				String key = entry.getKey();
				String value = entry.getValue();
				boolean applied = false;
				if (value != null) {
					try {
						builder.withShaderDefine(key, Integer.parseInt(value));
						applied = true;
					} catch (NumberFormatException ignored) {
					}
					if (!applied) {
						try {
							builder.withShaderDefine(key, Float.parseFloat(value));
							applied = true;
						} catch (NumberFormatException ignored) {
						}
					}
				}
				if (!applied) {
					builder.withShaderDefine(key);
				}
			}
		}

		for (String sampler : basePipeline.getSamplers()) {
			builder.withSampler(sampler);
		}
		for (RenderPipeline.UniformDescription uniform : basePipeline.getUniforms()) {
			builder.withUniform(uniform.name(), uniform.type());
		}

		RenderPipeline pipeline = builder.build();

		RenderSetup baseSetup = ((RenderTypeAccessor) (Object) base).wwaypoints$getState();
		RenderSetupAccessor setupAccessor = (RenderSetupAccessor) (Object) baseSetup;

		RenderSetup.RenderSetupBuilder setupBuilder = RenderSetup.builder(pipeline)
			.setLayeringTransform(setupAccessor.wwaypoints$getLayeringTransform())
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.setTextureTransform(setupAccessor.wwaypoints$getTextureTransform())
			.setOutline(setupAccessor.wwaypoints$getOutlineProperty())
			.bufferSize(setupAccessor.wwaypoints$getBufferSize());

		if (setupAccessor.wwaypoints$isUseLightmap()) {
			setupBuilder.useLightmap();
		}
		if (setupAccessor.wwaypoints$isUseOverlay()) {
			setupBuilder.useOverlay();
		}
		if (setupAccessor.wwaypoints$isAffectsCrumbling()) {
			setupBuilder.affectsCrumbling();
		}
		if (setupAccessor.wwaypoints$isSortOnUpload()) {
			setupBuilder.sortOnUpload();
		}

		for (Map.Entry<String, Object> entry : setupAccessor.wwaypoints$getTextureBindings().entrySet()) {
			RenderSetupTextureBindingAccessor binding = (RenderSetupTextureBindingAccessor) entry.getValue();
			Identifier location = binding.wwaypoints$getLocation();
			if (location != null && (location.equals(TextureAtlas.LOCATION_ITEMS) || location.equals(TextureAtlas.LOCATION_BLOCKS))) {
				location = atlas;
			}
			Supplier<GpuSampler> sampler = binding.wwaypoints$getSampler();
			if (location != null && location.equals(atlas)) {
				sampler = WaypointWorldRenderer::iconLabelNearestSampler;
			}
			setupBuilder.withTexture(entry.getKey(), location, sampler);
		}

		RenderSetup setup = setupBuilder.createRenderSetup();
		RenderType created = RenderTypeInvoker.wwaypoints$create("wwaypoints_item_xray_" + basePath + "_" + atlasPath, setup);
		byAtlas.put(atlas, created);
		return created;
	}

	private static volatile GpuSampler ICON_LABEL_NEAREST_SAMPLER;

	private static GpuSampler iconLabelNearestSampler() {
		GpuSampler existing = ICON_LABEL_NEAREST_SAMPLER;
		if (existing != null) {
			return existing;
		}
		synchronized (WaypointWorldRenderer.class) {
			existing = ICON_LABEL_NEAREST_SAMPLER;
			if (existing != null) {
				return existing;
			}
			ICON_LABEL_NEAREST_SAMPLER = new GlSampler(
				AddressMode.CLAMP_TO_EDGE,
				AddressMode.CLAMP_TO_EDGE,
				FilterMode.NEAREST,
				FilterMode.NEAREST,
				1,
				OptionalDouble.empty()
			);
			return ICON_LABEL_NEAREST_SAMPLER;
		}
	}

	private static MultiBufferSource mainTargetConsumers(MultiBufferSource delegate) {
		return type -> delegate.getBuffer(forceMainTarget(type));
	}

	/**
	 * Some vanilla {@link RenderType}s (notably text) can be wired to non-main output targets that are only
	 * composited during specific renderer phases. When we draw custom labels, we need the glyphs to land on the
	 * main target immediately, otherwise only our background quad will be visible.
	 */
	private static RenderType forceMainTarget(RenderType base) {
		if (base == null) {
			return null;
		}
		RenderType cached = MAIN_TARGET_TYPES.get(base);
		if (cached != null) {
			return cached;
		}

		RenderSetup baseSetup = ((RenderTypeAccessor) (Object) base).wwaypoints$getState();
		RenderSetupAccessor setupAccessor = (RenderSetupAccessor) (Object) baseSetup;
		if (setupAccessor.wwaypoints$getOutputTarget() == OutputTarget.MAIN_TARGET) {
			MAIN_TARGET_TYPES.put(base, base);
			return base;
		}

		RenderPipeline pipeline = base.pipeline();
		Identifier baseId = pipeline != null ? pipeline.getLocation() : null;
		String basePath = baseId != null ? baseId.getPath().replace('/', '_') : "unknown";
		String name = "wwaypoints_main_target_" + basePath;

		RenderSetup.RenderSetupBuilder setupBuilder = RenderSetup.builder(pipeline)
			.setLayeringTransform(setupAccessor.wwaypoints$getLayeringTransform())
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.setTextureTransform(setupAccessor.wwaypoints$getTextureTransform())
			.setOutline(setupAccessor.wwaypoints$getOutlineProperty())
			.bufferSize(setupAccessor.wwaypoints$getBufferSize());

		if (setupAccessor.wwaypoints$isUseLightmap()) {
			setupBuilder.useLightmap();
		}
		if (setupAccessor.wwaypoints$isUseOverlay()) {
			setupBuilder.useOverlay();
		}
		if (setupAccessor.wwaypoints$isAffectsCrumbling()) {
			setupBuilder.affectsCrumbling();
		}
		// Intentionally DO NOT inherit sort-on-upload for text. Sorting can reorder shadow vs glyph quads and
		// cause the shadow to render on top at certain angles.

		for (Map.Entry<String, Object> entry : setupAccessor.wwaypoints$getTextureBindings().entrySet()) {
			RenderSetupTextureBindingAccessor binding = (RenderSetupTextureBindingAccessor) entry.getValue();
			setupBuilder.withTexture(entry.getKey(), binding.wwaypoints$getLocation(), binding.wwaypoints$getSampler());
		}

		RenderType created = RenderTypeInvoker.wwaypoints$create(name, setupBuilder.createRenderSetup());
		MAIN_TARGET_TYPES.put(base, created);
		return created;
	}

	private static RenderType forceMainTargetNoCull(RenderType base) {
		if (base == null) {
			return null;
		}
		RenderType cached = MAIN_TARGET_NO_CULL_TYPES.get(base);
		if (cached != null) {
			return cached;
		}

		RenderSetup baseSetup = ((RenderTypeAccessor) (Object) base).wwaypoints$getState();
		RenderSetupAccessor setupAccessor = (RenderSetupAccessor) (Object) baseSetup;
		boolean alreadyMain = setupAccessor.wwaypoints$getOutputTarget() == OutputTarget.MAIN_TARGET;
		boolean alreadyNoCull = base.pipeline() == null || !base.pipeline().isCull();
		if (alreadyMain && alreadyNoCull) {
			MAIN_TARGET_NO_CULL_TYPES.put(base, base);
			return base;
		}

		RenderPipeline basePipeline = base.pipeline();
		RenderPipeline pipeline = basePipeline;
		if (basePipeline != null && basePipeline.isCull()) {
			Identifier baseId = basePipeline.getLocation();
			String basePath = baseId != null ? baseId.getPath().replace('/', '_') : "unknown";
			String name = "wwaypoints_nocull_" + basePath + "_" + Integer.toHexString(System.identityHashCode(base));

			PipelineBuilderCompat builder = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation(name)
				.withVertexShader(basePipeline.getVertexShader())
				.withFragmentShader(basePipeline.getFragmentShader())
				.withVertexFormat(basePipeline.getVertexFormat(), basePipeline.getVertexFormatMode())
				.withDepthTestFunction(depthTestFunction(basePipeline))
				.withDepthWrite(writeDepth(basePipeline))
				.withCull(false)
				.withPolygonMode(basePipeline.getPolygonMode())
				.withColorLogic(colorLogic(basePipeline))
				.withColorWrite(writeColor(basePipeline), writeAlpha(basePipeline))
				.withDepthBias(depthBiasScaleFactor(basePipeline), depthBiasConstant(basePipeline));

			blendFunction(basePipeline).ifPresentOrElse(builder::withBlend, builder::withoutBlend);

			ShaderDefines defines = basePipeline.getShaderDefines();
			if (defines != null && !defines.isEmpty()) {
				for (String flag : defines.flags()) {
					builder.withShaderDefine(flag);
				}
				for (Map.Entry<String, String> entry : defines.values().entrySet()) {
					String key = entry.getKey();
					String value = entry.getValue();
					boolean applied = false;
					if (value != null) {
						try {
							builder.withShaderDefine(key, Integer.parseInt(value));
							applied = true;
						} catch (NumberFormatException ignored) {
						}
						if (!applied) {
							try {
								builder.withShaderDefine(key, Float.parseFloat(value));
								applied = true;
							} catch (NumberFormatException ignored) {
							}
						}
					}
					if (!applied) {
						builder.withShaderDefine(key);
					}
				}
			}

			for (String sampler : basePipeline.getSamplers()) {
				builder.withSampler(sampler);
			}
			for (RenderPipeline.UniformDescription uniform : basePipeline.getUniforms()) {
				builder.withUniform(uniform.name(), uniform.type());
			}

			pipeline = builder.build();
		}

		RenderSetup.RenderSetupBuilder setupBuilder = RenderSetup.builder(pipeline)
			.setLayeringTransform(setupAccessor.wwaypoints$getLayeringTransform())
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.setTextureTransform(setupAccessor.wwaypoints$getTextureTransform())
			.setOutline(setupAccessor.wwaypoints$getOutlineProperty())
			.bufferSize(setupAccessor.wwaypoints$getBufferSize());

		if (setupAccessor.wwaypoints$isUseLightmap()) {
			setupBuilder.useLightmap();
		}
		if (setupAccessor.wwaypoints$isUseOverlay()) {
			setupBuilder.useOverlay();
		}
			if (setupAccessor.wwaypoints$isAffectsCrumbling()) {
				setupBuilder.affectsCrumbling();
			}
			// Intentionally DO NOT inherit sort-on-upload for text-like layers. Sorting can reorder shadow vs glyph
			// quads and cause shadow/background artifacts at certain angles.

			for (Map.Entry<String, Object> entry : setupAccessor.wwaypoints$getTextureBindings().entrySet()) {
				RenderSetupTextureBindingAccessor binding = (RenderSetupTextureBindingAccessor) entry.getValue();
				setupBuilder.withTexture(entry.getKey(), binding.wwaypoints$getLocation(), binding.wwaypoints$getSampler());
			}

		String createdName;
		Identifier loc = pipeline != null ? pipeline.getLocation() : null;
		if (loc != null) {
			createdName = "wwaypoints_main_target_nocull_" + loc.getPath().replace('/', '_') + "_" + Integer.toHexString(System.identityHashCode(base));
		} else {
			createdName = "wwaypoints_main_target_nocull_" + Integer.toHexString(System.identityHashCode(base));
		}
		RenderType created = RenderTypeInvoker.wwaypoints$create(createdName, setupBuilder.createRenderSetup());
		MAIN_TARGET_NO_CULL_TYPES.put(base, created);
		return created;
	}

	private static RenderType forceMainTargetNoCullNoDepthWrite(RenderType base) {
		if (base == null) {
			return null;
		}
		RenderType cached = MAIN_TARGET_NO_CULL_NO_DEPTH_WRITE_TYPES.get(base);
		if (cached != null) {
			return cached;
		}

		RenderSetup baseSetup = ((RenderTypeAccessor) (Object) base).wwaypoints$getState();
		RenderSetupAccessor setupAccessor = (RenderSetupAccessor) (Object) baseSetup;
		RenderPipeline basePipeline = base.pipeline();
		if (setupAccessor.wwaypoints$getOutputTarget() == OutputTarget.MAIN_TARGET
			&& basePipeline != null
			&& !basePipeline.isCull()
			&& !writeDepth(basePipeline)) {
			MAIN_TARGET_NO_CULL_NO_DEPTH_WRITE_TYPES.put(base, base);
			return base;
		}

		RenderPipeline pipeline = basePipeline;
		if (basePipeline != null) {
			Identifier baseId = basePipeline.getLocation();
			String basePath = baseId != null ? baseId.getPath().replace('/', '_') : "unknown";
			String name = "wwaypoints_nocull_nodepthwrite_" + basePath + "_" + Integer.toHexString(System.identityHashCode(base));

			PipelineBuilderCompat builder = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation(name)
				.withVertexShader(basePipeline.getVertexShader())
				.withFragmentShader(basePipeline.getFragmentShader())
				.withVertexFormat(basePipeline.getVertexFormat(), basePipeline.getVertexFormatMode())
				.withDepthTestFunction(depthTestFunction(basePipeline))
				.withDepthWrite(false)
				.withCull(false)
				.withPolygonMode(basePipeline.getPolygonMode())
				.withColorLogic(colorLogic(basePipeline))
				.withColorWrite(writeColor(basePipeline), writeAlpha(basePipeline))
				.withDepthBias(depthBiasScaleFactor(basePipeline), depthBiasConstant(basePipeline));

			blendFunction(basePipeline).ifPresentOrElse(builder::withBlend, builder::withoutBlend);

			ShaderDefines defines = basePipeline.getShaderDefines();
			if (defines != null && !defines.isEmpty()) {
				for (String flag : defines.flags()) {
					builder.withShaderDefine(flag);
				}
				for (Map.Entry<String, String> entry : defines.values().entrySet()) {
					String key = entry.getKey();
					String value = entry.getValue();
					boolean applied = false;
					if (value != null) {
						try {
							builder.withShaderDefine(key, Integer.parseInt(value));
							applied = true;
						} catch (NumberFormatException ignored) {
						}
						if (!applied) {
							try {
								builder.withShaderDefine(key, Float.parseFloat(value));
								applied = true;
							} catch (NumberFormatException ignored) {
							}
						}
					}
					if (!applied) {
						builder.withShaderDefine(key);
					}
				}
			}

			for (String sampler : basePipeline.getSamplers()) {
				builder.withSampler(sampler);
			}
			for (RenderPipeline.UniformDescription uniform : basePipeline.getUniforms()) {
				builder.withUniform(uniform.name(), uniform.type());
			}

			pipeline = builder.build();
		}

		RenderSetup.RenderSetupBuilder setupBuilder = RenderSetup.builder(pipeline)
			.setLayeringTransform(setupAccessor.wwaypoints$getLayeringTransform())
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.setTextureTransform(setupAccessor.wwaypoints$getTextureTransform())
			.setOutline(setupAccessor.wwaypoints$getOutlineProperty())
			.bufferSize(setupAccessor.wwaypoints$getBufferSize());

		if (setupAccessor.wwaypoints$isUseLightmap()) {
			setupBuilder.useLightmap();
		}
		if (setupAccessor.wwaypoints$isUseOverlay()) {
			setupBuilder.useOverlay();
		}
		if (setupAccessor.wwaypoints$isAffectsCrumbling()) {
			setupBuilder.affectsCrumbling();
		}
		// Intentionally DO NOT inherit sort-on-upload for text-like layers.

		for (Map.Entry<String, Object> entry : setupAccessor.wwaypoints$getTextureBindings().entrySet()) {
			RenderSetupTextureBindingAccessor binding = (RenderSetupTextureBindingAccessor) entry.getValue();
			setupBuilder.withTexture(entry.getKey(), binding.wwaypoints$getLocation(), binding.wwaypoints$getSampler());
		}

		String createdName;
		Identifier loc = pipeline != null ? pipeline.getLocation() : null;
		if (loc != null) {
			createdName = "wwaypoints_main_target_nocull_nodepthwrite_" + loc.getPath().replace('/', '_') + "_" + Integer.toHexString(System.identityHashCode(base));
		} else {
			createdName = "wwaypoints_main_target_nocull_nodepthwrite_" + Integer.toHexString(System.identityHashCode(base));
		}
		RenderType created = RenderTypeInvoker.wwaypoints$create(createdName, setupBuilder.createRenderSetup());
		MAIN_TARGET_NO_CULL_NO_DEPTH_WRITE_TYPES.put(base, created);
		return created;
	}

	private static RenderType forceMainTargetNoCullNoDepth(RenderType base) {
		if (base == null) {
			return null;
		}
		RenderType cached = MAIN_TARGET_NO_CULL_NO_DEPTH_TYPES.get(base);
		if (cached != null) {
			return cached;
		}

		RenderSetup baseSetup = ((RenderTypeAccessor) (Object) base).wwaypoints$getState();
		RenderSetupAccessor setupAccessor = (RenderSetupAccessor) (Object) baseSetup;
		RenderPipeline basePipeline = base.pipeline();
		if (setupAccessor.wwaypoints$getOutputTarget() == OutputTarget.MAIN_TARGET
			&& basePipeline != null
			&& !basePipeline.isCull()
			&& depthTestFunction(basePipeline) == CompareOp.ALWAYS_PASS) {
			MAIN_TARGET_NO_CULL_NO_DEPTH_TYPES.put(base, base);
			return base;
		}

		RenderPipeline pipeline = basePipeline;
		if (basePipeline != null) {
			Identifier baseId = basePipeline.getLocation();
			String basePath = baseId != null ? baseId.getPath().replace('/', '_') : "unknown";
			String name = "wwaypoints_nocull_nodepth_" + basePath + "_" + Integer.toHexString(System.identityHashCode(base));

			PipelineBuilderCompat builder = pipelineBuilder(new RenderPipeline.Snippet[0])
				.withLocation(name)
				.withVertexShader(basePipeline.getVertexShader())
				.withFragmentShader(basePipeline.getFragmentShader())
				.withVertexFormat(basePipeline.getVertexFormat(), basePipeline.getVertexFormatMode())
				.withDepthTestFunction(CompareOp.ALWAYS_PASS)
				.withDepthWrite(false)
				.withCull(false)
				.withPolygonMode(basePipeline.getPolygonMode())
				.withColorLogic(colorLogic(basePipeline))
				.withColorWrite(writeColor(basePipeline), writeAlpha(basePipeline))
				.withDepthBias(depthBiasScaleFactor(basePipeline), depthBiasConstant(basePipeline));

			blendFunction(basePipeline).ifPresentOrElse(builder::withBlend, builder::withoutBlend);

			ShaderDefines defines = basePipeline.getShaderDefines();
			if (defines != null && !defines.isEmpty()) {
				for (String flag : defines.flags()) {
					builder.withShaderDefine(flag);
				}
				for (Map.Entry<String, String> entry : defines.values().entrySet()) {
					String key = entry.getKey();
					String value = entry.getValue();
					boolean applied = false;
					if (value != null) {
						try {
							builder.withShaderDefine(key, Integer.parseInt(value));
							applied = true;
						} catch (NumberFormatException ignored) {
						}
						if (!applied) {
							try {
								builder.withShaderDefine(key, Float.parseFloat(value));
								applied = true;
							} catch (NumberFormatException ignored) {
							}
						}
					}
					if (!applied) {
						builder.withShaderDefine(key);
					}
				}
			}

			for (String sampler : basePipeline.getSamplers()) {
				builder.withSampler(sampler);
			}
			for (RenderPipeline.UniformDescription uniform : basePipeline.getUniforms()) {
				builder.withUniform(uniform.name(), uniform.type());
			}

			pipeline = builder.build();
		}

		RenderSetup.RenderSetupBuilder setupBuilder = RenderSetup.builder(pipeline)
			.setLayeringTransform(setupAccessor.wwaypoints$getLayeringTransform())
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.setTextureTransform(setupAccessor.wwaypoints$getTextureTransform())
			.setOutline(setupAccessor.wwaypoints$getOutlineProperty())
			.bufferSize(setupAccessor.wwaypoints$getBufferSize());

		if (setupAccessor.wwaypoints$isUseLightmap()) {
			setupBuilder.useLightmap();
		}
		if (setupAccessor.wwaypoints$isUseOverlay()) {
			setupBuilder.useOverlay();
		}
		if (setupAccessor.wwaypoints$isAffectsCrumbling()) {
			setupBuilder.affectsCrumbling();
		}
		// Intentionally DO NOT inherit sort-on-upload for text-like layers.

		for (Map.Entry<String, Object> entry : setupAccessor.wwaypoints$getTextureBindings().entrySet()) {
			RenderSetupTextureBindingAccessor binding = (RenderSetupTextureBindingAccessor) entry.getValue();
			setupBuilder.withTexture(entry.getKey(), binding.wwaypoints$getLocation(), binding.wwaypoints$getSampler());
		}

		String createdName;
		Identifier loc = pipeline != null ? pipeline.getLocation() : null;
		if (loc != null) {
			createdName = "wwaypoints_main_target_nocull_nodepth_" + loc.getPath().replace('/', '_') + "_" + Integer.toHexString(System.identityHashCode(base));
		} else {
			createdName = "wwaypoints_main_target_nocull_nodepth_" + Integer.toHexString(System.identityHashCode(base));
		}
		RenderType created = RenderTypeInvoker.wwaypoints$create(createdName, setupBuilder.createRenderSetup());
		MAIN_TARGET_NO_CULL_NO_DEPTH_TYPES.put(base, created);
		return created;
	}

	private static ItemDisplayContext resolveItemTransform(WwConfig.LabelItemTransform transform) {
		if (transform == null) {
			return ItemDisplayContext.GUI;
		}
		return switch (transform) {
			case FIXED -> ItemDisplayContext.FIXED;
			case GROUND -> ItemDisplayContext.GROUND;
			case GUI -> ItemDisplayContext.GUI;
		};
	}

	private static final class LabelDebugSettings {
		final float baseScale;
		final float scaleMin;
		final float scaleMax;
		final float distanceMin;
		final float distanceMax;
		final float distanceExponent;
		final float iconSizePixels;
		final int bgOpacity;
		final float bgPad;
		final float eyeOffset;
		final float yawOffset;
		final float pitchOffset;
		final boolean scaleWithDistance;
		final boolean useConjugateRotation;
		final WwConfig.LabelBillboardMode billboardMode;
		final WwConfig.LabelItemTransform itemTransform;

		private LabelDebugSettings(
			float baseScale,
			float scaleMin,
			float scaleMax,
			float distanceMin,
			float distanceMax,
			float distanceExponent,
			float iconSizePixels,
			int bgOpacity,
			float bgPad,
			float eyeOffset,
			float yawOffset,
			float pitchOffset,
			boolean scaleWithDistance,
			boolean useConjugateRotation,
			WwConfig.LabelBillboardMode billboardMode,
			WwConfig.LabelItemTransform itemTransform
		) {
			this.baseScale = baseScale;
			this.scaleMin = scaleMin;
			this.scaleMax = scaleMax;
			this.distanceMin = distanceMin;
			this.distanceMax = distanceMax;
			this.distanceExponent = distanceExponent;
			this.iconSizePixels = iconSizePixels;
			this.bgOpacity = bgOpacity;
			this.bgPad = bgPad;
			this.eyeOffset = eyeOffset;
			this.yawOffset = yawOffset;
			this.pitchOffset = pitchOffset;
			this.scaleWithDistance = scaleWithDistance;
			this.useConjugateRotation = useConjugateRotation;
			this.billboardMode = billboardMode;
			this.itemTransform = itemTransform;
		}

		static LabelDebugSettings defaults() {
			return new LabelDebugSettings(
				ICON_BASE_SCALE,
				0.0f,
				Float.MAX_VALUE,
				1.0f,
				Float.MAX_VALUE,
				1.0f,
				ICON_SIZE_PIXELS,
				140,
				ICON_BG_PAD,
				ICON_EYE_OFFSET,
				0.0f,
				0.0f,
				true,
				true,
				WwConfig.LabelBillboardMode.CAMERA,
				WwConfig.LabelItemTransform.GUI
			);
		}

		static LabelDebugSettings from(WwConfig cfg) {
			float baseScale = cfg.debugLabelBaseScale > 0.0f ? cfg.debugLabelBaseScale : ICON_BASE_SCALE;
			float scaleMin = Math.max(0.0f, cfg.debugLabelScaleMin);
			float scaleMax = cfg.debugLabelScaleMax > 0.0f ? cfg.debugLabelScaleMax : Float.MAX_VALUE;
			if (scaleMax < scaleMin) {
				scaleMax = scaleMin;
			}
			float distanceMin = Math.max(0.1f, cfg.debugLabelDistanceMin);
			float distanceMax = cfg.debugLabelDistanceMax > 0.0f ? cfg.debugLabelDistanceMax : Float.MAX_VALUE;
			if (distanceMax < distanceMin) {
				distanceMax = distanceMin;
			}
			float distanceExponent = Math.max(0.1f, cfg.debugLabelDistanceExponent);
			float iconSizePixels = Math.max(1.0f, cfg.debugLabelIconSizePixels);
			int bgOpacity = Mth.clamp(cfg.debugLabelBgOpacity, 0, 255);
			float bgPad = Math.max(0.0f, cfg.debugLabelBgPad);
			float eyeOffset = cfg.debugLabelEyeOffset;
			float yawOffset = cfg.debugLabelYawOffset;
			float pitchOffset = cfg.debugLabelPitchOffset;
			WwConfig.LabelBillboardMode billboardMode = cfg.debugLabelBillboardMode != null
				? cfg.debugLabelBillboardMode
				: WwConfig.LabelBillboardMode.CAMERA;
			WwConfig.LabelItemTransform itemTransform = cfg.debugLabelItemTransform != null
				? cfg.debugLabelItemTransform
				: WwConfig.LabelItemTransform.GUI;

			return new LabelDebugSettings(
				baseScale,
				scaleMin,
				scaleMax,
				distanceMin,
				distanceMax,
				distanceExponent,
				iconSizePixels,
				bgOpacity,
				bgPad,
				eyeOffset,
				yawOffset,
				pitchOffset,
				cfg.debugLabelScaleWithDistance,
				cfg.debugLabelUseConjugateRotation,
				billboardMode,
				itemTransform
			);
		}
	}

	private static final class DoubleRef {
		double value = Double.POSITIVE_INFINITY;
	}

	private static final class ImmediateSubmitNodeCollector implements SubmitNodeCollector {
		private MultiBufferSource buffers;
		private float alphaMul = 1.0f;
		private boolean throughWalls = false;
		private final IdentityHashMap<RenderType, VertexConsumer> alphaConsumers = new IdentityHashMap<>();

		void begin(MultiBufferSource buffers, float alphaMul, boolean throughWalls) {
			this.buffers = buffers;
			this.alphaMul = Mth.clamp(alphaMul, 0.0f, 1.0f);
			this.throughWalls = throughWalls;
			this.alphaConsumers.clear();
		}

		@Override
		public OrderedSubmitNodeCollector order(int order) {
			return this;
		}

		@Override
		public void submitShadow(PoseStack poseStack, float radius, java.util.List<net.minecraft.client.renderer.entity.state.EntityRenderState.ShadowPiece> pieces) {
		}

		@Override
		public void submitNameTag(PoseStack poseStack, Vec3 pos, int maxDistance, net.minecraft.network.chat.Component text, boolean indirect, int color, double squaredDistance, CameraRenderState cameraState) {
		}

		@Override
		public void submitText(PoseStack poseStack, float x, float y, net.minecraft.util.FormattedCharSequence text, boolean shadow, Font.DisplayMode displayMode, int color, int packedLight, int background, int packedOverlay) {
		}

		@Override
		public void submitFlame(PoseStack poseStack, net.minecraft.client.renderer.entity.state.EntityRenderState state, Quaternionf rotation) {
		}

		@Override
		public void submitLeash(PoseStack poseStack, net.minecraft.client.renderer.entity.state.EntityRenderState.LeashState state) {
		}

		@Override
		public <S> void submitModel(net.minecraft.client.model.Model<? super S> model, S state, PoseStack poseStack, RenderType renderType, int packedLight, int packedOverlay, int packedColor, net.minecraft.client.renderer.texture.TextureAtlasSprite texture, int overlay, net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
		}

		@Override
		public void submitModelPart(net.minecraft.client.model.geom.ModelPart modelPart, PoseStack poseStack, RenderType renderType, int packedLight, int packedOverlay, net.minecraft.client.renderer.texture.TextureAtlasSprite texture, boolean mirror, boolean translucent, int packedColor, net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay crumblingOverlay, int overlay) {
		}

		@Override
		public void submitMovingBlock(PoseStack poseStack, net.minecraft.client.renderer.block.MovingBlockRenderState renderState) {
		}

		@Override
		public void submitBlockModel(PoseStack poseStack, RenderType renderType, java.util.List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> modelParts, int[] tintLayers, int packedLight, int packedOverlay, int packedColor) {
		}

		@Override
		public void submitBreakingBlockModel(PoseStack poseStack, net.minecraft.client.renderer.block.dispatch.BlockStateModel model, long packedPositions, int packedColor) {
		}

		@Override
		public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int packedLight, int packedOverlay, int seed, int[] tintLayers, List<BakedQuad> quads, ItemStackRenderState.FoilType foilType) {
			TextureAtlasSprite sprite = !quads.isEmpty() ? quads.get(0).materialInfo().sprite() : null;
			Identifier atlas = sprite != null ? sprite.atlasLocation() : TextureAtlas.LOCATION_ITEMS;
			RenderType baseType = !quads.isEmpty() ? quads.get(0).materialInfo().itemRenderType() : RenderTypes.itemTranslucent(atlas);
			RenderType outType = throughWalls ? xrayItemRenderType(baseType, atlas) : baseType;
			boolean usedShaderAlpha = false;
			MultiBufferSource out = buffers;
			if (alphaMul < 0.999f) {
				usedShaderAlpha = setShaderColorSupported(1.0f, 1.0f, 1.0f, alphaMul);
				if (!usedShaderAlpha) {
					out = type -> alphaConsumers.computeIfAbsent(type, t -> new AlphaVertexConsumer(buffers.getBuffer(t), alphaMul));
				}
			}
			try {
				VertexConsumer consumer = out.getBuffer(outType);
				com.mojang.blaze3d.vertex.QuadInstance quadInstance = new com.mojang.blaze3d.vertex.QuadInstance();
				quadInstance.setOverlayCoords(packedOverlay);
				quadInstance.setLightCoords(packedLight);
				PoseStack.Pose pose = poseStack.last();
				for (BakedQuad quad : quads) {
					int color = 0xFFFFFFFF;
					if (quad.materialInfo().isTinted()) {
						int tintIndex = quad.materialInfo().tintIndex();
						if (tintLayers != null && tintIndex >= 0 && tintIndex < tintLayers.length) {
							color = tintLayers[tintIndex];
						}
					}
					quadInstance.setColor(color);
					consumer.putBakedQuad(pose, quad, quadInstance);
				}
			} finally {
				if (usedShaderAlpha) {
					setShaderColorSupported(1.0f, 1.0f, 1.0f, 1.0f);
				}
			}
		}

		@Override
		public void submitCustomGeometry(PoseStack poseStack, RenderType renderType, SubmitNodeCollector.CustomGeometryRenderer renderer) {
			renderer.render(poseStack.last(), buffers.getBuffer(renderType));
		}

		@Override
		public void submitParticleGroup(SubmitNodeCollector.ParticleGroupRenderer renderer) {
		}
	}

	private static final class PipelineBuilderCompat {
		private final RenderPipeline.Builder delegate;
		private ColorTargetState colorTargetState = ColorTargetState.DEFAULT;
		private DepthStencilState depthStencilState = DepthStencilState.DEFAULT;

		private PipelineBuilderCompat(RenderPipeline.Builder delegate) {
			this.delegate = delegate;
		}

		private PipelineBuilderCompat withLocation(String location) {
			delegate.withLocation(location);
			return this;
		}

		private PipelineBuilderCompat withLocation(Identifier location) {
			delegate.withLocation(location);
			return this;
		}

		private PipelineBuilderCompat withVertexShader(String shader) {
			delegate.withVertexShader(shader);
			return this;
		}

		private PipelineBuilderCompat withVertexShader(Identifier shader) {
			delegate.withVertexShader(shader);
			return this;
		}

		private PipelineBuilderCompat withFragmentShader(String shader) {
			delegate.withFragmentShader(shader);
			return this;
		}

		private PipelineBuilderCompat withFragmentShader(Identifier shader) {
			delegate.withFragmentShader(shader);
			return this;
		}

		private PipelineBuilderCompat withShaderDefine(String name) {
			delegate.withShaderDefine(name);
			return this;
		}

		private PipelineBuilderCompat withShaderDefine(String name, int value) {
			delegate.withShaderDefine(name, value);
			return this;
		}

		private PipelineBuilderCompat withShaderDefine(String name, float value) {
			delegate.withShaderDefine(name, value);
			return this;
		}

		private PipelineBuilderCompat withSampler(String sampler) {
			delegate.withSampler(sampler);
			return this;
		}

		private PipelineBuilderCompat withUniform(String name, UniformType type) {
			delegate.withUniform(name, type);
			return this;
		}

		private PipelineBuilderCompat withCull(boolean cull) {
			delegate.withCull(cull);
			return this;
		}

		private PipelineBuilderCompat withVertexFormat(com.mojang.blaze3d.vertex.VertexFormat format, com.mojang.blaze3d.vertex.VertexFormat.Mode mode) {
			delegate.withVertexFormat(format, mode);
			return this;
		}

		private PipelineBuilderCompat withPolygonMode(com.mojang.blaze3d.platform.PolygonMode mode) {
			delegate.withPolygonMode(mode);
			return this;
		}

		private PipelineBuilderCompat withBlend(BlendFunction blendFunction) {
			colorTargetState = new ColorTargetState(java.util.Optional.ofNullable(blendFunction), colorTargetState.writeMask());
			delegate.withColorTargetState(colorTargetState);
			return this;
		}

		private PipelineBuilderCompat withoutBlend() {
			colorTargetState = new ColorTargetState(java.util.Optional.empty(), colorTargetState.writeMask());
			delegate.withColorTargetState(colorTargetState);
			return this;
		}

		private PipelineBuilderCompat withDepthTestFunction(CompareOp depthTest) {
			depthStencilState = new DepthStencilState(depthTest, depthStencilState.writeDepth(), depthStencilState.depthBiasScaleFactor(), depthStencilState.depthBiasConstant());
			delegate.withDepthStencilState(depthStencilState);
			return this;
		}

		private PipelineBuilderCompat withDepthWrite(boolean writeDepth) {
			depthStencilState = new DepthStencilState(depthStencilState.depthTest(), writeDepth, depthStencilState.depthBiasScaleFactor(), depthStencilState.depthBiasConstant());
			delegate.withDepthStencilState(depthStencilState);
			return this;
		}

		private PipelineBuilderCompat withColorLogic(Object ignored) {
			return this;
		}

		private PipelineBuilderCompat withColorWrite(boolean writeColor, boolean writeAlpha) {
			int mask = (writeColor ? ColorTargetState.WRITE_COLOR : 0) | (writeAlpha ? ColorTargetState.WRITE_ALPHA : 0);
			colorTargetState = new ColorTargetState(colorTargetState.blendFunction(), mask);
			delegate.withColorTargetState(colorTargetState);
			return this;
		}

		private PipelineBuilderCompat withDepthBias(float scaleFactor, float constant) {
			depthStencilState = new DepthStencilState(depthStencilState.depthTest(), depthStencilState.writeDepth(), scaleFactor, constant);
			delegate.withDepthStencilState(depthStencilState);
			return this;
		}

		private RenderPipeline build() {
			return delegate.build();
		}
	}

	private static final class AlphaVertexConsumer implements VertexConsumer {
		private final VertexConsumer delegate;
		private final float alphaMul;

		private AlphaVertexConsumer(VertexConsumer delegate, float alphaMul) {
			this.delegate = delegate;
			this.alphaMul = alphaMul;
		}

		private int scaleAlpha(int a) {
			return Mth.clamp(Math.round(a * alphaMul), 0, 255);
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			delegate.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			delegate.setColor(r, g, b, scaleAlpha(a));
			return this;
		}

		@Override
		public VertexConsumer setColor(int argb) {
			int a = (argb >>> 24) & 0xFF;
			int rgb = argb & 0xFFFFFF;
			delegate.setColor((scaleAlpha(a) << 24) | rgb);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			delegate.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			delegate.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			delegate.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			delegate.setNormal(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float lineWidth) {
			delegate.setLineWidth(lineWidth);
			return this;
		}
	}

	private static volatile boolean SHADER_COLOR_SUPPORTED_CHECKED = false;
	private static volatile Method SET_SHADER_COLOR_METHOD = null;

	private static boolean setShaderColorSupported(float r, float g, float b, float a) {
		Method method = SET_SHADER_COLOR_METHOD;
		if (!SHADER_COLOR_SUPPORTED_CHECKED) {
			synchronized (WaypointWorldRenderer.class) {
				if (!SHADER_COLOR_SUPPORTED_CHECKED) {
					try {
						method = RenderSystem.class.getMethod("setShaderColor", float.class, float.class, float.class, float.class);
					} catch (NoSuchMethodException ignored) {
						method = null;
					}
					SET_SHADER_COLOR_METHOD = method;
					SHADER_COLOR_SUPPORTED_CHECKED = true;
				} else {
					method = SET_SHADER_COLOR_METHOD;
				}
			}
		}
		if (method == null) {
			return false;
		}
		try {
			method.invoke(null, r, g, b, a);
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}

}
