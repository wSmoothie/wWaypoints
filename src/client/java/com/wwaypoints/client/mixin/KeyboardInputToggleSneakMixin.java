package com.wwaypoints.client.mixin;

import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputToggleSneakMixin {
	@org.spongepowered.asm.mixin.Shadow
	private static float calculateImpulse(boolean positive, boolean negative) {
		throw new UnsupportedOperationException();
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void wwaypoints$applyToggleSneakAfterVanillaInputTick(CallbackInfo ci) {
		if (!wWaypointsClient.isToggleSneakEnabled()) {
			return;
		}
		if (wWaypointsClient.isToggleSneakInteractionSuppressed()) {
			return;
		}
		if (!wWaypointsClient.areToggleSneakImprovementsEnabled()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.screen != null) {
				return;
			}
		}
		ClientInputAccessor accessor = (ClientInputAccessor) this;
		Input keyPresses = accessor.wwaypoints$getKeyPresses();
		if (keyPresses == null || keyPresses.shift()) {
			return;
		}

		Input updated = new Input(
			keyPresses.forward(),
			keyPresses.backward(),
			keyPresses.left(),
			keyPresses.right(),
			keyPresses.jump(),
			true,
			keyPresses.sprint()
		);
		accessor.wwaypoints$setKeyPresses(updated);
		accessor.wwaypoints$setMoveVector(new Vec2(
			calculateImpulse(updated.left(), updated.right()),
			calculateImpulse(updated.forward(), updated.backward())
		).normalized());
	}
}
