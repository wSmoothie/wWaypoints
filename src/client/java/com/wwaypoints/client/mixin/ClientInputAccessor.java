package com.wwaypoints.client.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientInput.class)
public interface ClientInputAccessor {
	@Accessor("keyPresses")
	Input wwaypoints$getKeyPresses();

	@Accessor("keyPresses")
	void wwaypoints$setKeyPresses(Input input);

	@Accessor("moveVector")
	Vec2 wwaypoints$getMoveVector();

	@Accessor("moveVector")
	void wwaypoints$setMoveVector(Vec2 moveVector);
}
