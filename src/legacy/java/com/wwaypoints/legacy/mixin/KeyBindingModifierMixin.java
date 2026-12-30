package com.wwaypoints.legacy.mixin;

import com.wwaypoints.client.KeybindModifierGuard;
import com.wwaypoints.legacy.input.KeyMapping;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.8.9 counterpart of the newer versions' KeyMappingClickModifierMixin: records the modifier state when a key is
 * pressed, and drops that record on release or when every key is released. Input itself is never changed.
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingModifierMixin {
	@Inject(method = "click", at = @At("HEAD"))
	private static void wwaypoints$recordPressModifiers(int code, CallbackInfo ci) {
		if (code != 0) KeybindModifierGuard.recordPress(KeyMapping.fromBindingCode(code));
	}

	@Inject(method = "set", at = @At("HEAD"))
	private static void wwaypoints$recordRelease(int code, boolean down, CallbackInfo ci) {
		if (!down && code != 0) KeybindModifierGuard.recordRelease(KeyMapping.fromBindingCode(code));
	}

	@Inject(method = "releaseAll", at = @At("HEAD"))
	private static void wwaypoints$clearPendingPresses(CallbackInfo ci) {
		KeybindModifierGuard.reset();
	}
}
