package com.wwaypoints.render;

import com.mojang.blaze3d.opengl.GlSampler;
import com.wwaypoints.client.GroupData;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointFadeDefaults;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.mixin.GameRendererAccessor;
import com.wwaypoints.client.mixin.GuiGraphicsAccessor;
import com.wwaypoints.wWaypointsClient;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Matrix3x2f;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;

public final class WaypointOverlayLabelRenderer {
	private static final int SOFT_CAP = 200;
	private static final int BOX_GAP_PX = 3;
	private static final int BASE_ICON_PX = 16;
	private static final int MIN_ICON_PX = 6;
	private static final int MAX_ICON_PX = 26;
	private static final float SCALE_REFERENCE_DISTANCE_BLOCKS = 50.0f;
	private static final double SCALE_DISTANCE_EXPONENT_DEFAULT = 0.25;
	private static final double MIN_FORWARD_DEPTH = 1e-3;
	private static final double HIDE_FADE_RANGE_BLOCKS = 8.0;
	private static final int DISTANCE_NEAR_FADE_START_BLOCKS = 20;
	private static final int DISTANCE_NEAR_FADE_END_BLOCKS = 16;
	private static final String WAYPOINT_ICON_ALPHA_PREFIX = "wwaypoints_icon_alpha:";
	private static volatile GpuSampler ICON_LABEL_NEAREST_SAMPLER;

	private static final Map<String, DoubleRef> GROUP_MIN_DIST_SQ = new HashMap<>();
	private static final float[] TMP_SCREEN = new float[2];
	private static final double[] TMP_POS3 = new double[3];

	private static Waypoint[] tmpWaypoints = new Waypoint[SOFT_CAP];
	private static double[] tmpDistSq = new double[SOFT_CAP];
	private static double[] tmpWorldX = new double[SOFT_CAP];
	private static double[] tmpWorldY = new double[SOFT_CAP];
	private static double[] tmpWorldZ = new double[SOFT_CAP];
	private static float[] tmpAlpha = new float[SOFT_CAP];
	private static float[] tmpIconScale = new float[SOFT_CAP];
	private static boolean[] tmpShowDistance = new boolean[SOFT_CAP];

	private WaypointOverlayLabelRenderer() {
	}

	private static double labelEyeOffsetFor(WwConfig cfg, Waypoint wp) {
		if (cfg == null) {
			return 0.0;
		}
		float base = cfg.labelEyeOffset;
		if (wp == null) {
			return base;
		}
		WwConfig.TypeDefaults d;
		if (wp.getType() == Waypoint.Type.CLUMP) {
			d = cfg.clumpDefaults;
		} else if (wp.getType() == Waypoint.Type.NORMAL) {
			d = cfg.singleWaypointDefaults;
		} else {
			return base;
		}
		if (d != null && d.overrideLabelStylist && d.labelEyeOffset != null && Float.isFinite(d.labelEyeOffset)) {
			return d.labelEyeOffset;
		}
		return base;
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

	public static void clearSpriteCache() {
		// no-op; icons are rendered via GuiGraphics#renderItem which uses vanilla caches
	}

	public static void render(GuiGraphics guiGraphics, DeltaTracker tickDelta, WaypointManager waypointManager, WwConfig cfg) {
		if (guiGraphics == null || waypointManager == null || cfg == null) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.player == null) {
			return;
		}

		boolean hideActive = wWaypointsClient.areWaypointsHidden();
		int hideThreshold = Math.max(0, cfg.hideWaypointsDistanceThreshold);
		double hideThresholdSq = (double) hideThreshold * (double) hideThreshold;
		if (hideActive && hideThreshold <= 0) {
			return;
		}

		Font font = mc.font;
		if (font == null) {
			return;
		}

		int screenW = mc.getWindow().getGuiScaledWidth();
		int screenH = mc.getWindow().getGuiScaledHeight();
		if (screenW <= 0 || screenH <= 0) {
			return;
		}

		Camera cam = mc.gameRenderer.getMainCamera();
		Vec3 camPos = cam.position();
		Quaternionf camRot = cam.rotation();

		float partialTick = tickDelta != null ? tickDelta.getGameTimeDeltaPartialTick(true) : 0.0f;
		float fovDeg = ((GameRendererAccessor) (Object) mc.gameRenderer).wwaypoints$invokeGetFov(cam, partialTick, true);
		double focalLength = (screenH * 0.5) / Math.tan(Math.toRadians(fovDeg) * 0.5);
		double centerX = screenW * 0.5;
		double centerY = screenH * 0.5;

		float labelFovScaleMul = 1.0f;
		if (cfg.ignoreFov) {
			float referenceFovDeg = cfg.ignoreFovBaselineDeg;
			if (!Float.isFinite(referenceFovDeg) || referenceFovDeg < 10.0f || referenceFovDeg > 170.0f) {
				referenceFovDeg = (float) mc.options.fov().get();
			}
			referenceFovDeg = Mth.clamp(referenceFovDeg, 10.0f, 170.0f);
			double tanHalfCurrentFov = Math.tan(Math.toRadians(fovDeg) * 0.5);
			double tanHalfReferenceFov = Math.tan(Math.toRadians(referenceFovDeg) * 0.5);
			if (Double.isFinite(tanHalfCurrentFov) && Double.isFinite(tanHalfReferenceFov) && tanHalfCurrentFov > 1e-6 && tanHalfReferenceFov > 1e-6) {
				labelFovScaleMul = (float) (tanHalfReferenceFov / tanHalfCurrentFov);
				labelFovScaleMul = Mth.clamp(labelFovScaleMul, 0.05f, 20.0f);
			}
		}

		double playerX = mc.player.getX();
		double playerY = mc.player.getY();
		double playerZ = mc.player.getZ();
		boolean itemFocus = wWaypointsClient.isWaypointMenuItemFocusActive();
		com.wwaypoints.client.WaypointMenuNavigation.State navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();

		resetGroupMinDistSq();
		updateGroupMinDistSq(waypointManager, playerX, playerY, playerZ, navState);

		int selected = 0;
		double farthest = Double.NEGATIVE_INFINITY;
		int farthestIdx = -1;

		List<Waypoint> waypoints = waypointManager.getInternal();
		for (int i = 0; i < waypoints.size(); i++) {
			Waypoint wp = waypoints.get(i);
			if (wp == null) continue;
			if (wp.getType() != Waypoint.Type.NORMAL && wp.getType() != Waypoint.Type.CLUMP) continue;
			if (waypointManager.isHiddenIncludingGroup(wp, navState)) continue;
			if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(wp.getId())) continue;
			if (!wp.getDisplayMode().includesLabel()) continue;

			String groupId = waypointManager.getGroupIdForWaypoint(wp.getId());
			boolean groupCollapseEnabled = groupId != null && !itemFocus;
			if (groupCollapseEnabled) {
				double cutoff = Math.max(0.0, cfg.groupCollapseDistance);
				Waypoint group = groupId != null ? waypointManager.getById(groupId) : null;
				if (group != null && group.getType() == Waypoint.Type.GROUP && group.hasGroupCollapseDistanceOverride()) {
					cutoff = Math.max(0.0, group.getGroupCollapseDistanceOverride());
				}
				double groupCollapseDistSq = cutoff * cutoff;
				double minSq = groupMinDistSq(groupId);
				if (minSq != Double.POSITIVE_INFINITY && minSq > groupCollapseDistSq) {
					continue;
				}
			}

			labelBasePos(waypointManager, wp, TMP_POS3);
			double wx = TMP_POS3[0];
			double wy = TMP_POS3[1];
			double wz = TMP_POS3[2];

			double dxP = wx - playerX;
			double dyP = wy - playerY;
			double dzP = wz - playerZ;
			double playerDistSq = dxP * dxP + dyP * dyP + dzP * dzP;
			float hideFade = 1.0f;
			double playerDist = Math.sqrt(playerDistSq);
			if (hideActive) {
				if (playerDistSq > hideThresholdSq) {
					continue;
				}
				double fadeStart = Math.max(0.0, hideThreshold - HIDE_FADE_RANGE_BLOCKS);
				if (playerDist > fadeStart) {
					hideFade = (float) ((hideThreshold - playerDist) / Math.max(0.001, HIDE_FADE_RANGE_BLOCKS));
					hideFade = Mth.clamp(hideFade, 0.0f, 1.0f);
					if (hideFade <= 0.02f) {
						continue;
					}
				}
			}

			float groupFade = 1.0f;
			if (groupCollapseEnabled) {
				double groupDist = playerDist;
				if (groupId != null) {
					double minSq = groupMinDistSq(groupId);
					if (minSq != Double.POSITIVE_INFINITY) {
						groupDist = Math.sqrt(minSq);
					}
				}
				double cutoff = Math.max(0.0, cfg.groupCollapseDistance);
				Waypoint group = groupId != null ? waypointManager.getById(groupId) : null;
				if (group != null && group.getType() == Waypoint.Type.GROUP && group.hasGroupCollapseDistanceOverride()) {
					cutoff = Math.max(0.0, group.getGroupCollapseDistanceOverride());
				}
				double start = Math.max(0.0, cutoff - 6.0);
				if (groupDist >= cutoff) {
					groupFade = 0.0f;
				} else if (groupDist > start) {
					groupFade = (float) (1.0 - (groupDist - start) / (cutoff - start));
				}
				if (groupFade <= 0.0f) {
					continue;
				}
			}

			float alphaMul = groupFade * hideFade;
			if (wp.getType() != Waypoint.Type.GROUP) {
				double fadeStart = 0.0;
				double fadeEnd = 0.0;
				if (wp.hasLabelFadeRangeOverride()) {
					fadeStart = wp.getLabelFadeStartBlocksOverride();
					fadeEnd = wp.getLabelFadeEndBlocksOverride();
				} else if (wp.isAutoSupplyDrop()) {
					WwConfig.HopliteAppearance a = cfg != null ? cfg.hopliteSupplyDropAppearance : null;
					fadeStart = (a != null && a.labelFadeStartBlocks != null) ? a.labelFadeStartBlocks : WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_START_BLOCKS;
					fadeEnd = (a != null && a.labelFadeEndBlocks != null) ? a.labelFadeEndBlocks : WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS;
				} else if (wWaypointsClient.isAutoPickWaypoint(wp)) {
					WwConfig.HopliteAppearance a = cfg != null ? cfg.hopliteAutoPickAppearance : null;
					fadeStart = (a != null && a.labelFadeStartBlocks != null) ? a.labelFadeStartBlocks : WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_START_BLOCKS;
					fadeEnd = (a != null && a.labelFadeEndBlocks != null) ? a.labelFadeEndBlocks : WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_END_BLOCKS;
				} else if (wp.isDeathWaypoint()) {
					WwConfig.HopliteAppearance a = cfg != null ? cfg.deathWaypointAppearance : null;
					fadeStart = (a != null && a.labelFadeStartBlocks != null) ? a.labelFadeStartBlocks : WaypointFadeDefaults.DEATH_LABEL_FADE_START_BLOCKS;
					fadeEnd = (a != null && a.labelFadeEndBlocks != null) ? a.labelFadeEndBlocks : WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
				} else if (cfg != null) {
					fadeStart = cfg.labelFadeStartBlocks != null ? cfg.labelFadeStartBlocks : 0.0;
					fadeEnd = cfg.labelFadeEndBlocks != null ? cfg.labelFadeEndBlocks : 0.0;
				}

				fadeStart = Math.max(0.0, fadeStart);
				fadeEnd = Math.max(0.0, fadeEnd);
				if (fadeStart < fadeEnd) {
					double tmp = fadeStart;
					fadeStart = fadeEnd;
					fadeEnd = tmp;
				}

				if (fadeStart > 0.0 || fadeEnd > 0.0) {
					double distForFade = playerDist;
					if (wp.isAutoSupplyDrop()) {
						distForFade = Math.sqrt(dxP * dxP + dzP * dzP);
					}

					if (distForFade <= fadeEnd) {
						continue;
					}
					if (distForFade < fadeStart && fadeStart > fadeEnd) {
						double t = (distForFade - fadeEnd) / Math.max(0.001, (fadeStart - fadeEnd));
						alphaMul *= (float) Mth.clamp(t, 0.0, 1.0);
					}
				}
			}
			if (wp.isAutoSupplyDrop()) {
				// Auto supply drop fade is handled by the unified label fade range (with legacy defaults when unset).
			}
			if (wp.isDeathWaypoint()) {
				// Death fade is handled by the unified label fade range (with legacy defaults when unset).
			}
			if (alphaMul <= 0.02f) {
				continue;
			}

			double worldY = wy + labelEyeOffsetFor(cfg, wp);
			double lx = wx - camPos.x;
			double ly = worldY - camPos.y;
			double lz = wz - camPos.z;
			double camDistSq = lx * lx + ly * ly + lz * lz;

			WaypointManager.ResolvedSettings settings = waypointManager.resolveSettings(wp, cfg);
			if (settings == null) continue;

			if (selected < SOFT_CAP) {
				tmpWaypoints[selected] = wp;
				tmpDistSq[selected] = camDistSq;
				tmpWorldX[selected] = wx;
				tmpWorldY[selected] = worldY;
				tmpWorldZ[selected] = wz;
				tmpAlpha[selected] = alphaMul;
				tmpIconScale[selected] = settings.iconScale;
				tmpShowDistance[selected] = settings.showDistance;
				if (camDistSq > farthest) {
					farthest = camDistSq;
					farthestIdx = selected;
				}
				selected++;
			} else if (camDistSq < farthest && farthestIdx >= 0) {
				tmpWaypoints[farthestIdx] = wp;
				tmpDistSq[farthestIdx] = camDistSq;
				tmpWorldX[farthestIdx] = wx;
				tmpWorldY[farthestIdx] = worldY;
				tmpWorldZ[farthestIdx] = wz;
				tmpAlpha[farthestIdx] = alphaMul;
				tmpIconScale[farthestIdx] = settings.iconScale;
				tmpShowDistance[farthestIdx] = settings.showDistance;

				farthest = tmpDistSq[0];
				farthestIdx = 0;
				for (int j = 1; j < selected; j++) {
					if (tmpDistSq[j] > farthest) {
						farthest = tmpDistSq[j];
						farthestIdx = j;
					}
				}
			}
		}

		for (Map.Entry<String, GroupData> entry : waypointManager.getGroupsByIdInternal().entrySet()) {
			String groupId = entry.getKey();
			GroupData data = entry.getValue();
			if (groupId == null || data == null) continue;

			double minSq = groupMinDistSq(groupId);
			if (minSq == Double.POSITIVE_INFINITY) continue;

			Waypoint group = waypointManager.getById(groupId);
			if (group == null || group.getType() != Waypoint.Type.GROUP) continue;
			if (waypointManager.isHiddenIncludingGroup(group, navState)) continue;
			if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(groupId)) continue;
			if (!group.getDisplayMode().includesLabel()) continue;

			if (data.size() <= 0) continue;

			double sumX = 0.0;
			double sumY = 0.0;
			double sumZ = 0.0;
			int count = 0;
			List<String> memberIds = data.getMemberIds();
			for (int i = 0; i < memberIds.size(); i++) {
				Waypoint member = waypointManager.getById(memberIds.get(i));
				if (member == null) continue;
				if (member.getType() != Waypoint.Type.NORMAL && member.getType() != Waypoint.Type.CLUMP) continue;
				if (waypointManager.isHiddenIncludingGroup(member, navState)) continue;
				if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(member.getId())) continue;
				if (!member.getDisplayMode().includesLabel() && !member.getDisplayMode().includesBlock()) continue;
				labelBasePos(waypointManager, member, TMP_POS3);
				sumX += TMP_POS3[0];
				sumY += TMP_POS3[1];
				sumZ += TMP_POS3[2];
				count++;
			}
			if (count <= 0) continue;

			double gx = sumX / count;
			double gy = sumY / count;
			double gz = sumZ / count;
			double worldY = gy + labelEyeOffsetFor(cfg, group);

			double dx = gx - camPos.x;
			double dy = worldY - camPos.y;
			double dz = gz - camPos.z;
			double camDistSq = dx * dx + dy * dy + dz * dz;

			double cutoff = Math.max(0.0, cfg.groupCollapseDistance);
			if (group.hasGroupCollapseDistanceOverride()) {
				cutoff = Math.max(0.0, group.getGroupCollapseDistanceOverride());
			}
			double minDist = Math.sqrt(minSq);
			double groupFadeStart = Math.max(0.0, cutoff - 6.0);
			if (minDist <= groupFadeStart) {
				continue;
			}
			float hideFade = 1.0f;
			if (hideActive) {
				if (minSq > hideThresholdSq) {
					continue;
				}
				double fadeStart = Math.max(0.0, hideThreshold - HIDE_FADE_RANGE_BLOCKS);
				if (minDist > fadeStart) {
					hideFade = (float) ((hideThreshold - minDist) / Math.max(0.001, HIDE_FADE_RANGE_BLOCKS));
					hideFade = Mth.clamp(hideFade, 0.0f, 1.0f);
					if (hideFade <= 0.02f) {
						continue;
					}
				}
			}
			float alphaMul = 1.0f;
			if (minDist < cutoff && cutoff > groupFadeStart) {
				alphaMul = (float) ((minDist - groupFadeStart) / Math.max(0.001, (cutoff - groupFadeStart)));
			}
			alphaMul *= hideFade;
			if (alphaMul <= 0.02f) continue;

			WaypointManager.ResolvedSettings settings = waypointManager.resolveSettings(group, cfg);
			if (settings == null) continue;

			if (selected < SOFT_CAP) {
				tmpWaypoints[selected] = group;
				tmpDistSq[selected] = camDistSq;
				tmpWorldX[selected] = gx;
				tmpWorldY[selected] = worldY;
				tmpWorldZ[selected] = gz;
				tmpAlpha[selected] = alphaMul;
				tmpIconScale[selected] = settings.iconScale;
				tmpShowDistance[selected] = settings.showDistance;
				if (camDistSq > farthest) {
					farthest = camDistSq;
					farthestIdx = selected;
				}
				selected++;
			} else if (camDistSq < farthest && farthestIdx >= 0) {
				tmpWaypoints[farthestIdx] = group;
				tmpDistSq[farthestIdx] = camDistSq;
				tmpWorldX[farthestIdx] = gx;
				tmpWorldY[farthestIdx] = worldY;
				tmpWorldZ[farthestIdx] = gz;
				tmpAlpha[farthestIdx] = alphaMul;
				tmpIconScale[farthestIdx] = settings.iconScale;
				tmpShowDistance[farthestIdx] = settings.showDistance;

				farthest = tmpDistSq[0];
				farthestIdx = 0;
				for (int j = 1; j < selected; j++) {
					if (tmpDistSq[j] > farthest) {
						farthest = tmpDistSq[j];
						farthestIdx = j;
					}
				}
			}
		}

		insertionSortByDistSq(tmpDistSq, selected);

		for (int i = selected - 1; i >= 0; i--) {
			Waypoint wp = tmpWaypoints[i];
			if (wp == null) continue;

			double worldX = tmpWorldX[i];
			double worldY = tmpWorldY[i];
			double worldZ = tmpWorldZ[i];
			double distSq = tmpDistSq[i];
			float alphaMul = tmpAlpha[i];
			float iconScale = tmpIconScale[i];
			boolean showDistance = tmpShowDistance[i];

			if (!worldToScreen(
				camPos.x, camPos.y, camPos.z,
				camRot,
				worldX, worldY, worldZ,
				focalLength,
				centerX,
				centerY,
				TMP_SCREEN
			)) {
				continue;
			}
			float sx = TMP_SCREEN[0];
			float sy = TMP_SCREEN[1];
			if (sx < 0.0f || sx > screenW || sy < 0.0f || sy > screenH) {
				continue;
			}

				drawLabel(
					guiGraphics,
					font,
					mc,
					cfg,
				waypointManager,
				wp,
				playerX, playerY, playerZ,
				worldX, worldY, worldZ,
				Math.sqrt(distSq),
				alphaMul,
					iconScale,
					showDistance,
					sx,
					sy,
					labelFovScaleMul
				);
			}
		}

	public static void renderPreview(
		GuiGraphics guiGraphics,
		WwConfig cfg,
		Waypoint waypoint,
		float screenX,
		float screenY,
		int distanceBlocks,
		float iconScale,
		boolean showDistance
	) {
		if (guiGraphics == null || cfg == null || waypoint == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.font == null) {
			return;
		}
			drawLabel(
				guiGraphics,
				mc.font,
				mc,
			cfg,
			null,
			waypoint,
			0.0, 0.0, 0.0,
			distanceBlocks, 0.0, 0.0,
			Math.max(0.0, distanceBlocks),
			1.0f,
				iconScale,
				showDistance,
				screenX,
				screenY,
				1.0f
			);
		}

		private static void drawLabel(
			GuiGraphics g,
		Font font,
		Minecraft mc,
		WwConfig cfg,
		WaypointManager waypointManager,
		Waypoint wp,
		double playerX,
		double playerY,
		double playerZ,
		double worldX,
		double worldY,
		double worldZ,
		double camDistance,
		float alphaMul,
			float iconScale,
			boolean showDistance,
			float screenX,
			float screenY,
			float fovScaleMul
		) {
			int bgAlpha = alphaPercentToAlpha(cfg.labelOpacityPercent, 255);
			int bgA = Mth.clamp(Math.round(bgAlpha * alphaMul), 0, 255);
			int textA = Mth.clamp(Math.round(255.0f * alphaMul), 0, 255);
		if (bgA <= 0 && textA <= 0) {
			return;
		}

		Waypoint.LabelType labelType = wp.getLabelType();
		if (labelType == Waypoint.LabelType.NONE) {
			labelType = Waypoint.LabelType.INITIAL;
		}

		double exactDistanceBlocks = distanceToPlayerDistance(worldX, worldY, worldZ, playerX, playerY, playerZ);
		int distanceBlocks = (int) Math.round(exactDistanceBlocks);
		String distanceText = showDistance ? wp.getDistanceLabel(distanceBlocks) : null;
		float distanceAlphaMul = distanceText != null && !distanceText.isEmpty()
			? distanceDisplayAlpha(cfg, exactDistanceBlocks)
			: 1.0f;

			float userScale = Mth.clamp(iconScale, 0.05f, 20.0f);
			float scale = computeFinalScale(userScale, camDistance);
			if (Float.isFinite(fovScaleMul) && fovScaleMul > 0.000001f) {
				scale *= fovScaleMul;
			}
			scale = Mth.clamp(scale, 0.01f, 200.0f);
			float labelContentScale = Mth.clamp(cfg.labelContentScale, 0.25f, 3.0f);
			float distanceContentScale = Mth.clamp(cfg.distanceContentScale, 0.25f, 3.0f);

		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		g.pose().translate(screenX / scale, screenY / scale);

		int baseBgRgb = cfg.colorLabels ? (wp.getColor() & 0xFFFFFF) : 0x000000;
		int bgArgb = (bgA << 24) | baseBgRgb;
		int textArgb = (textA << 24) | 0xFFFFFF;
		int shadowArgb = shadowColor(cfg, wp.getColor(), textA);

		int padPx = Mth.clamp(Math.round(cfg.labelBgPad), 0, 24);

		String mainText = null;
		String mainLetter = null;
		ItemStack mainItem = null;
		net.minecraft.resources.Identifier mainTex = null;
		int contentW;
		int contentH;
		if (labelType == Waypoint.LabelType.TEXT) {
			String base = wp.getType() == Waypoint.Type.CLUMP && waypointManager != null ? waypointManager.getClumpBaseName(wp) : wp.getBoxTextOrPositionLabel();
			mainText = base != null ? base : "";
			contentW = Math.max(0, font.width(mainText));
			contentH = font.lineHeight;
		} else {
			if (labelType == Waypoint.LabelType.INITIAL || wp.getIconLabelMode() == Waypoint.IconLabelMode.FIRST_LETTER) {
				// For clumps with no user-provided name, render "W" (same rule as normal waypoints),
				// even though the UI may show an auto-generated fallback display name like "Clump 1".
				mainLetter = wp.getFirstLetterOrW();
				if (cfg.initialAlwaysCapitalize && mainLetter != null && !mainLetter.isEmpty()) {
					mainLetter = mainLetter.toUpperCase(Locale.ROOT);
				}
				contentW = Math.max(0, font.width(mainLetter));
				contentH = font.lineHeight;
			} else {
				String iconId = wp.getIconId();
				mainTex = WaypointIcons.texture(iconId);
				if (mainTex == null) {
					mainItem = WaypointIcons.stack(iconId);
				}
				if (mainTex == null && mainItem == null) {
					String fallbackId = (cfg.labelIconFallbackId == null || cfg.labelIconFallbackId.isBlank()) ? "minecraft:grass_block" : cfg.labelIconFallbackId;
					mainTex = WaypointIcons.texture(fallbackId);
					if (mainTex == null) {
						mainItem = WaypointIcons.stack(fallbackId);
					}
				}
				contentW = BASE_ICON_PX;
				contentH = BASE_ICON_PX;
			}
		}

		float mainContentScale = (mainItem != null || mainTex != null) ? (labelContentScale * 0.75f) : labelContentScale;
		int mainBoxW = Math.max(1, (int) Math.ceil(contentW * mainContentScale) + padPx * 2);
		int mainBoxH = Math.max(1, (int) Math.ceil(contentH * mainContentScale) + padPx * 2);
		if (mainLetter != null && cfg.initialSquareBackground) {
			int size = Math.max(mainBoxW, mainBoxH);
			mainBoxW = size;
			mainBoxH = size;
		}
		// Keep boxes even-sized so integer centering doesn't bias to top/left when dimensions are odd.
		if ((mainBoxW & 1) == 1) mainBoxW++;
		if ((mainBoxH & 1) == 1) mainBoxH++;
		int mainX0 = -mainBoxW / 2;
		int mainY0 = -mainBoxH / 2;

		if (bgA > 0) {
			g.fill(mainX0, mainY0, mainX0 + mainBoxW, mainY0 + mainBoxH, bgArgb);
		}

		if (mainItem != null) {
			g.pose().pushMatrix();
			g.pose().scale(mainContentScale, mainContentScale);
			float a = Mth.clamp(alphaMul, 0.0f, 1.0f);
			String iconKey;
			try {
				iconKey = mainItem.getItem() != null && mainItem.getItem().builtInRegistryHolder() != null
					? String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mainItem.getItem()))
					: "item";
			} catch (Throwable t) {
				iconKey = "item";
			}
			int iconA = Mth.clamp(Math.round(255.0f * a), 0, 255);
			renderItemWithAlphaKeyed(g, mc, mainItem, iconKey, -BASE_ICON_PX / 2, -BASE_ICON_PX / 2, iconA);
			g.pose().popMatrix();
		} else if (mainTex != null) {
			g.pose().pushMatrix();
			g.pose().scale(mainContentScale, mainContentScale);
			int a = Mth.clamp(Math.round(255.0f * Mth.clamp(alphaMul, 0.0f, 1.0f)), 0, 255);
			int argb = (a << 24) | 0xFFFFFF;
			blitNearest(g, mc, mainTex, -BASE_ICON_PX / 2, -BASE_ICON_PX / 2, BASE_ICON_PX, BASE_ICON_PX, argb);
			g.pose().popMatrix();
		} else if (mainText != null) {
			drawCenteredStringScaled(g, font, mainText, 0, 0, textArgb, shadowArgb, labelContentScale);
		} else if (mainLetter != null) {
			drawCenteredStringScaled(g, font, mainLetter, 0, 0, textArgb, shadowArgb, labelContentScale);
		}

		if (distanceText != null && !distanceText.isEmpty()) {
			int distanceBgA = Mth.clamp(Math.round(bgA * distanceAlphaMul), 0, 255);
			int distanceTextA = Mth.clamp(Math.round(textA * distanceAlphaMul), 0, 255);
			int distanceTextArgb = (distanceTextA << 24) | 0xFFFFFF;
			int distanceShadowArgb = shadowColor(cfg, wp.getColor(), distanceTextA);
			int distW = Math.max(0, font.width(distanceText));
			int distH = font.lineHeight;
			int distBoxW = Math.max(1, (int) Math.ceil(distW * distanceContentScale) + padPx * 2);
			int distBoxH = Math.max(1, (int) Math.ceil(distH * distanceContentScale) + padPx * 2);
			if ((distBoxW & 1) == 1) distBoxW++;
			if ((distBoxH & 1) == 1) distBoxH++;
			int distCenterY = (mainBoxH / 2) + BOX_GAP_PX + (distBoxH / 2);
			int distX0 = -distBoxW / 2;
			int distY0 = distCenterY - distBoxH / 2;
			if (distanceBgA > 0) {
				int distanceBgArgb = (distanceBgA << 24) | baseBgRgb;
				g.fill(distX0, distY0, distX0 + distBoxW, distY0 + distBoxH, distanceBgArgb);
			}
			g.pose().pushMatrix();
			g.pose().translate(0.0f, distCenterY);
			drawCenteredStringScaled(g, font, distanceText, 0, 0, distanceTextArgb, distanceShadowArgb, distanceContentScale);
			g.pose().popMatrix();
		}

		g.pose().popMatrix();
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

	private static void renderItemWithAlpha(GuiGraphics g, Minecraft mc, ItemStack item, int x, int y, float alphaMul) {
		if (g == null || item == null || item.isEmpty()) {
			return;
		}
		int iconA = Mth.clamp(Math.round(255.0f * Mth.clamp(alphaMul, 0.0f, 1.0f)), 0, 255);
		if (iconA >= 255) {
			renderItemWithAlphaKeyed(g, mc, item, "item", x, y, 255);
			return;
		}
		renderItemWithAlphaKeyed(g, mc, item, "item", x, y, iconA);
	}

	private static void renderItemWithAlphaKeyed(GuiGraphics g, Minecraft mc, ItemStack item, String cacheKey, int x, int y, int iconA) {
		if (g == null || item == null || item.isEmpty()) {
			return;
		}
		iconA = Mth.clamp(iconA, 0, 255);
		if (mc == null || mc.level == null || mc.player == null) {
			g.renderItem(item, x, y);
			return;
		}
		GuiRenderState renderState = ((GuiGraphicsAccessor) (Object) g).wwaypoints$getGuiRenderState();
		if (renderState == null) {
			g.renderItem(item, x, y);
			return;
		}

		TrackingItemStackRenderState itemState = new TrackingItemStackRenderState();
		mc.getItemModelResolver().updateForTopItem(itemState, item, ItemDisplayContext.GUI, mc.level, mc.player, 0);

		String key = cacheKey != null ? cacheKey : "";
		String name = WAYPOINT_ICON_ALPHA_PREFIX + key + ":" + iconA;
		renderState.submitItem(new GuiItemRenderState(name, new Matrix3x2f(g.pose()), itemState, x, y, null));
	}

	private static void drawString(GuiGraphics g, Font font, String text, int x, int y, int argb, int shadowArgb) {
		if (text == null || text.isEmpty()) return;
		if (((shadowArgb >>> 24) & 0xFF) != 0) {
			g.drawString(font, text, x + 1, y + 1, shadowArgb, false);
		}
		g.drawString(font, text, x, y, argb, false);
	}

	private static GpuSampler iconLabelNearestSampler() {
		GpuSampler existing = ICON_LABEL_NEAREST_SAMPLER;
		if (existing != null) {
			return existing;
		}
		synchronized (WaypointOverlayLabelRenderer.class) {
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

	private static void blitNearest(GuiGraphics g, Minecraft mc, net.minecraft.resources.Identifier tex, int x, int y, int w, int h, int argb) {
		if (g == null || tex == null) {
			return;
		}
		int tinted = argb;
		if (mc == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, tinted);
			return;
		}
		GuiRenderState renderState;
		try {
			renderState = ((GuiGraphicsAccessor) (Object) g).wwaypoints$getGuiRenderState();
		} catch (Throwable t) {
			renderState = null;
		}
		if (renderState == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, tinted);
			return;
		}
		AbstractTexture texture;
		try {
			texture = mc.getTextureManager().getTexture(tex);
		} catch (Throwable t) {
			texture = null;
		}
		if (texture == null || texture.getTextureView() == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, tinted);
			return;
		}

		TextureSetup setup = TextureSetup.singleTexture(texture.getTextureView(), iconLabelNearestSampler());
		renderState.submitBlitToCurrentLayer(new BlitRenderState(
			RenderPipelines.GUI_TEXTURED,
			setup,
			new Matrix3x2f(g.pose()),
			x,
			y,
			x + w,
			y + h,
			0.0f,
			1.0f,
			0.0f,
			1.0f,
			tinted,
			null,
			null
		));
	}

	private static void drawCenteredStringScaled(GuiGraphics g, Font font, String text, int centerX, int centerY, int argb, int shadowArgb, float scale) {
		if (text == null || text.isEmpty()) {
			return;
		}
		int width = font.width(text);
		if (width <= 0) {
			return;
		}
		float s = Mth.clamp(scale, 0.01f, 20.0f);
		// Use floor half-sizes to avoid the odd-size rounding bias that makes single-letter initials appear too high/left.
		int halfW = width / 2;
		int halfH = font.lineHeight / 2;
		if (s >= 0.999f && s <= 1.001f) {
			drawString(g, font, text, centerX - halfW, centerY - halfH, argb, shadowArgb);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(centerX, centerY);
		g.pose().scale(s, s);
		drawString(g, font, text, -halfW, -halfH, argb, shadowArgb);
		g.pose().popMatrix();
	}

	private static void resetGroupMinDistSq() {
		for (DoubleRef ref : GROUP_MIN_DIST_SQ.values()) {
			ref.value = Double.POSITIVE_INFINITY;
		}
	}

	private static void updateGroupMinDistSq(WaypointManager waypointManager, double px, double py, double pz, com.wwaypoints.client.WaypointMenuNavigation.State navState) {
		List<Waypoint> waypoints = waypointManager.getInternal();
		for (int i = 0; i < waypoints.size(); i++) {
			Waypoint wp = waypoints.get(i);
			if (wp == null) continue;
			if (wp.getType() != Waypoint.Type.NORMAL && wp.getType() != Waypoint.Type.CLUMP) continue;
			if (waypointManager.isHiddenIncludingGroup(wp, navState)) continue;
			if (!wWaypointsClient.allowsWaypointInWaypointMenuNavigationScope(wp.getId())) continue;
			if (!wp.getDisplayMode().includesLabel() && !wp.getDisplayMode().includesBlock()) continue;
			String groupId = waypointManager.getGroupIdForWaypoint(wp.getId());
			if (groupId == null) continue;

			labelBasePos(waypointManager, wp, TMP_POS3);
			double wx = TMP_POS3[0];
			double wy = TMP_POS3[1];
			double wz = TMP_POS3[2];

			double dx = wx - px;
			double dy = wy - py;
			double dz = wz - pz;
			double distSq = dx * dx + dy * dy + dz * dz;

			DoubleRef ref = GROUP_MIN_DIST_SQ.computeIfAbsent(groupId, k -> new DoubleRef());
			if (distSq < ref.value) ref.value = distSq;
		}
	}

	private static double groupMinDistSq(String groupId) {
		if (groupId == null) return Double.POSITIVE_INFINITY;
		DoubleRef ref = GROUP_MIN_DIST_SQ.get(groupId);
		return ref != null ? ref.value : Double.POSITIVE_INFINITY;
	}

	private static void labelBasePos(WaypointManager manager, Waypoint wp, double[] out3) {
		if (out3 == null || out3.length < 3 || manager == null || wp == null) return;
		if (wp.getType() == Waypoint.Type.CLUMP && manager.clumpAverageInto(wp.getId(), out3)) {
			out3[0] = out3[0] + 0.5;
			out3[2] = out3[2] + 0.5;
			return;
		}
		BlockPos p = wp.getPosition();
		out3[0] = p.getX() + 0.5;
		out3[1] = p.getY();
		out3[2] = p.getZ() + 0.5;
	}

	private static void insertionSortByDistSq(double[] distSq, int count) {
		for (int i = 1; i < count; i++) {
			double keyDist = distSq[i];
			Waypoint keyWp = tmpWaypoints[i];
			double keyX = tmpWorldX[i];
			double keyY = tmpWorldY[i];
			double keyZ = tmpWorldZ[i];
			float keyA = tmpAlpha[i];
			float keyScale = tmpIconScale[i];
			boolean keyShow = tmpShowDistance[i];

			int j = i - 1;
			while (j >= 0 && distSq[j] > keyDist) {
				distSq[j + 1] = distSq[j];
				tmpWaypoints[j + 1] = tmpWaypoints[j];
				tmpWorldX[j + 1] = tmpWorldX[j];
				tmpWorldY[j + 1] = tmpWorldY[j];
				tmpWorldZ[j + 1] = tmpWorldZ[j];
				tmpAlpha[j + 1] = tmpAlpha[j];
				tmpIconScale[j + 1] = tmpIconScale[j];
				tmpShowDistance[j + 1] = tmpShowDistance[j];
				j--;
			}
			distSq[j + 1] = keyDist;
			tmpWaypoints[j + 1] = keyWp;
			tmpWorldX[j + 1] = keyX;
			tmpWorldY[j + 1] = keyY;
			tmpWorldZ[j + 1] = keyZ;
			tmpAlpha[j + 1] = keyA;
			tmpIconScale[j + 1] = keyScale;
			tmpShowDistance[j + 1] = keyShow;
		}
	}

	private static boolean worldToScreen(
		double camX,
		double camY,
		double camZ,
		Quaternionf camRot,
		double worldX,
		double worldY,
		double worldZ,
		double focalLength,
		double centerX,
		double centerY,
		float[] out2
	) {
		if (out2 == null || out2.length < 2) return false;
		double rx = worldX - camX;
		double ry = worldY - camY;
		double rz = worldZ - camZ;

		// Camera.rotation() is used as a billboard rotation (camera->world). For view/projection we need world->camera.
		// For a unit quaternion, inverse == conjugate.
		double qx = -camRot.x;
		double qy = -camRot.y;
		double qz = -camRot.z;
		double qw = camRot.w;

		double tx = 2.0 * (qy * rz - qz * ry);
		double ty = 2.0 * (qz * rx - qx * rz);
		double tz = 2.0 * (qx * ry - qy * rx);

		double vx = rx + qw * tx + (qy * tz - qz * ty);
		double vy = ry + qw * ty + (qz * tx - qx * tz);
		double vz = rz + qw * tz + (qx * ty - qy * tx);

		// Vanilla view space looks down -Z.
		double forward = -vz;
		if (!(forward > MIN_FORWARD_DEPTH)) {
			return false;
		}

		double sx = centerX + (vx / forward) * focalLength;
		double sy = centerY - (vy / forward) * focalLength;
		if (!Double.isFinite(sx) || !Double.isFinite(sy)) {
			return false;
		}
		out2[0] = (float) sx;
		out2[1] = (float) sy;
		return true;
	}

	private static float computeFinalScale(float userScale, double camDistance) {
		double distance = Math.max(0.01, camDistance);
		WwConfig cfg = wWaypointsClient.getConfig();
		double exp = cfg != null ? cfg.waypointScaleExponent : SCALE_DISTANCE_EXPONENT_DEFAULT;
		exp = Mth.clamp(exp, 0.0, 2.0);
		double distScale = Math.pow(SCALE_REFERENCE_DISTANCE_BLOCKS / distance, exp);
		double desiredIconPx = BASE_ICON_PX * (double) userScale * distScale;
		double clampedIconPx = Mth.clamp(desiredIconPx, MIN_ICON_PX, MAX_ICON_PX);
		return (float) (clampedIconPx / BASE_ICON_PX);
	}

	private static int alphaPercentToAlpha(int percent, int defaultAlpha) {
		if (percent < 0) {
			return defaultAlpha;
		}
		return (int) Math.round((Mth.clamp(percent, 0, 100) / 100.0) * 255.0);
	}

	private static int shadowColor(WwConfig cfg, int waypointRgb, int textAlpha) {
		if (cfg.labelTextShadow != null && !cfg.labelTextShadow) {
			return 0;
		}
		float opacityMul = Mth.clamp(cfg.labelTextShadowOpacityPercent, 0, 100) / 100.0f;
		int a = Mth.clamp(Math.round(textAlpha * opacityMul), 0, 255);
		if (a <= 0) {
			return 0;
		}
		if (cfg.colorLabels) {
			float mul = Mth.clamp(cfg.labelTextShadowDarkenMul, 0.05f, 1.0f);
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

	private static double distanceToPlayerDistance(double worldX, double worldY, double worldZ, double playerX, double playerY, double playerZ) {
		double dx = worldX - playerX;
		double dy = worldY - playerY;
		double dz = worldZ - playerZ;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static final class DoubleRef {
		double value = Double.POSITIVE_INFINITY;
	}
}
