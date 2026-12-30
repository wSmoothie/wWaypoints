package com.wwaypoints.legacy.mixin;

import com.wwaypoints.client.ModKeybindings;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.8.9 counterpart of KeyMappingCompareToMixin: in Controls, wWaypoints' categories come after the game's, in the
 * order wWaypoints, Create wWaypoint, and quick-create keys keep their preset order. 1.8.9 otherwise sorts
 * categories by their translated names, so this keeps one consistent order rather than only swapping our own.
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingOrderMixin {
	@Inject(method = "compareTo(Lnet/minecraft/client/options/KeyBinding;)I", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$sortModKeybinds(KeyBinding other, CallbackInfoReturnable<Integer> cir) {
		if (other == null) return;
		KeyBinding self = (KeyBinding) (Object) this;
		int selfCategory = categoryOrder(self.getCategory());
		int otherCategory = categoryOrder(other.getCategory());
		if (selfCategory < 0 && otherCategory < 0) return;
		if (selfCategory != otherCategory) {
			cir.setReturnValue(selfCategory < 0 ? -1 : otherCategory < 0 ? 1 : Integer.compare(selfCategory, otherCategory));
			return;
		}
		int selfCreate = ModKeybindings.createPresetKeyOrder(self.getName());
		int otherCreate = ModKeybindings.createPresetKeyOrder(other.getName());
		if (selfCreate >= 0 && otherCreate >= 0) cir.setReturnValue(Integer.compare(selfCreate, otherCreate));
	}

	private static int categoryOrder(String category) {
		if (category == null) return -1;
		return switch (category) {
			case "key.categories.wwaypoints" -> 0;
			case "key.categories.wwaypoints.create_waypoint" -> 1;
			default -> -1;
		};
	}
}
