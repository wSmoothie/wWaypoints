package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.world.phys.Vec3;
import net.minecraft.client.render.entity.EntityRenderDispatcher;

/**
 * 1.8.9 stand-in for Mojang's {@code Camera}. Like Mojang's, its position is the eye: the camera entity's interpolated
 * position plus its eye height. (1.8.9 itself draws the world relative to the feet; the world render hook moves the GL
 * origin up to the eye so shared code can draw relative to this position.)
 */
public final class Camera {
	private final EntityRenderDispatcher dispatcher;

	Camera(EntityRenderDispatcher dispatcher) {
		this.dispatcher = dispatcher;
	}

	public static Camera current() {
		return new Camera(net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher());
	}

	/**
	 * Where the view is: the eye in first person, pulled back in third person. 1.8.9 works this out from the frame's own
	 * view matrix ({@code Camera.offset()}, from the camera entity's feet), which also follows mods that move the
	 * camera; before the first frame the third-person placement is computed the way 1.8.9's GameRenderer does it.
	 */
	public Vec3 getPosition() {
		net.minecraft.util.math.Vec3d offset = net.minecraft.client.render.Camera.offset();
		if (offset != null && dispatcher.camera != null) {
			return new Vec3(dispatcher.cameraX + offset.x, dispatcher.cameraY + offset.y, dispatcher.cameraZ + offset.z);
		}
		Vec3 eye = new Vec3(dispatcher.cameraX, dispatcher.cameraY + eyeHeight(), dispatcher.cameraZ);
		return eye.add(thirdPersonOffset(eye));
	}

	/** From 1.8.9's render origin (the camera entity's feet) to {@link #getPosition()}, for the world render hook. */
	public Vec3 originOffset() {
		Vec3 position = getPosition();
		return new Vec3(position.x - dispatcher.cameraX, position.y - dispatcher.cameraY, position.z - dispatcher.cameraZ);
	}

	// Same placement as 1.8.9's GameRenderer: 4 blocks back along the view (or toward the front view), shortened by eight
	// slightly offset raycasts so the camera stays in front of blocks.
	private Vec3 thirdPersonOffset(Vec3 eye) {
		net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
		net.minecraft.entity.Entity entity = dispatcher.camera;
		if (minecraft.options == null || minecraft.options.perspective == 0 || entity == null || minecraft.world == null) return Vec3.ZERO;
		if (entity instanceof net.minecraft.entity.living.LivingEntity living && living.isSleeping()) return Vec3.ZERO;
		double distance = 4.0;
		double yaw = Math.toRadians(entity.yaw);
		double pitch = Math.toRadians(entity.pitch + (minecraft.options.perspective == 2 ? 180.0F : 0.0F));
		double dx = -Math.sin(yaw) * Math.cos(pitch) * distance;
		double dz = Math.cos(yaw) * Math.cos(pitch) * distance;
		double dy = -Math.sin(pitch) * distance;
		net.minecraft.util.math.Vec3d from = new net.minecraft.util.math.Vec3d(eye.x, eye.y, eye.z);
		for (int i = 0; i < 8; i++) {
			double ox = ((i & 1) * 2 - 1) * 0.1;
			double oy = ((i >> 1 & 1) * 2 - 1) * 0.1;
			double oz = ((i >> 2 & 1) * 2 - 1) * 0.1;
			net.minecraft.world.HitResult hit = minecraft.world.rayTrace(
				new net.minecraft.util.math.Vec3d(eye.x + ox, eye.y + oy, eye.z + oz),
				new net.minecraft.util.math.Vec3d(eye.x - dx + ox + oz, eye.y - dy + oy, eye.z - dz + oz));
			if (hit != null && hit.facePos != null) distance = Math.min(distance, hit.facePos.distanceTo(from));
		}
		double scale = distance / 4.0;
		return new Vec3(-dx * scale, -dy * scale, -dz * scale);
	}

	/** How far above 1.8.9's render origin (the camera entity's feet) the eye is. */
	public float eyeHeight() {
		return dispatcher.camera == null ? 0.0F : dispatcher.camera.getEyeHeight();
	}

	public Vec3 position() {
		return getPosition();
	}

	public float getYRot() {
		return dispatcher.cameraYaw;
	}

	/** 1.8.9 turns the yaw for the front view already; the pitch flips too, as in Mojang's front view. */
	public float getXRot() {
		net.minecraft.client.options.GameOptions options = net.minecraft.client.Minecraft.getInstance().options;
		return options != null && options.perspective == 2 ? -dispatcher.cameraPitch : dispatcher.cameraPitch;
	}

	public float yRot() {
		return getYRot();
	}

	public float xRot() {
		return getXRot();
	}

	public boolean isInitialized() {
		return dispatcher.camera != null;
	}
}
