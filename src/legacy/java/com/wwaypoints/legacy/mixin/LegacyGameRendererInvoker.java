package com.wwaypoints.legacy.mixin;

import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 1.8.9's field of view (with sprint and potion effects), for the label renderer's projection. */
@Mixin(GameRenderer.class)
public interface LegacyGameRendererInvoker {
	@Invoker("getFov")
	float wwaypoints$getFov(float tickDelta, boolean changingFov);
}
