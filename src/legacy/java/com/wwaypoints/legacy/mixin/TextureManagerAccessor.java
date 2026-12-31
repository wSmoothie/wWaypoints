package com.wwaypoints.legacy.mixin;

import net.minecraft.client.render.texture.Texture;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** 1.8.9 frees a closed texture's picture on the graphics card but keeps its pixels in this map until the game exits. */
@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
	@Accessor("textures")
	Map<Identifier, Texture> wwaypoints$textures();
}
