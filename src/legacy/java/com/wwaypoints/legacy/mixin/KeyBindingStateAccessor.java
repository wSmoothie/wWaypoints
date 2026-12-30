package com.wwaypoints.legacy.mixin;

import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets one binding's held state, like Mojang's KeyMapping.setDown; 1.8.9's static setter only reaches one binding per key. */
@Mixin(KeyBinding.class)
public interface KeyBindingStateAccessor {
	@Accessor("pressed")
	void wwaypoints$setPressed(boolean pressed);
}
