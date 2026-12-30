package com.wwaypoints.legacy.client;

import com.wwaypoints.client.mixin.GameRendererAccessor;
import com.wwaypoints.legacy.mixin.LegacyGameRendererInvoker;

/** 1.8.9 stand-in for Mojang's {@code GameRenderer}: the field of view, including 1.8.9's FOV effects. */
public final class GameRenderer implements GameRendererAccessor {
	private final net.minecraft.client.render.GameRenderer renderer;

	GameRenderer(net.minecraft.client.render.GameRenderer renderer) {
		this.renderer = renderer;
	}

	public net.minecraft.client.render.GameRenderer unwrap() {
		return renderer;
	}

	public Camera getMainCamera() {
		return Camera.current();
	}

	@Override
	public double wwaypoints$invokeGetFov(Camera camera, float tickDelta, boolean changingFov) {
		return ((LegacyGameRendererInvoker) renderer).wwaypoints$getFov(tickDelta, changingFov);
	}
}
