package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.fabric.api.event.player.UseBlockCallback;
import com.wwaypoints.legacy.world.InteractionHand;
import com.wwaypoints.legacy.world.InteractionResult;
import com.wwaypoints.legacy.world.phys.BlockHitResult;
import com.wwaypoints.legacy.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fires the use-block callback when the player right-clicks a block; anything but PASS cancels the click. */
@Mixin(net.minecraft.client.Minecraft.class)
public abstract class MinecraftUseMixin {
	@Inject(method = "doUse", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$useBlock(CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		client.sync();
		if (client.player == null || client.level == null) return;
		if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		InteractionResult result = UseBlockCallback.EVENT.fire(client.player, client.level, InteractionHand.MAIN_HAND, hit);
		if (result != InteractionResult.PASS) ci.cancel();
	}
}
