package com.wwaypoints.legacy;

import com.wwaypoints.legacy.client.LegacyClientEvents;
import com.wwaypoints.legacy.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.input.KeyCodes;
import com.wwaypoints.legacy.network.chat.Translations;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.resource.language.I18n;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * The first thing wWaypoints runs on 1.8.9: connects the Mojang-shaped stand-ins to the game (key and mouse state for
 * the GLFW stand-in, translations for text components, OSL's tick and stop events) before the shared client starts.
 */
public final class LegacyBootstrap implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		GLFW.install(new GLFW.Backend() {
			@Override
			public boolean isKeyDown(int glfwKey) {
				int key = KeyCodes.toLwjgl(glfwKey);
				return key != 0 && Keyboard.isCreated() && Keyboard.isKeyDown(key);
			}

			@Override
			public boolean isMouseButtonDown(int glfwButton) {
				return Mouse.isCreated() && Mouse.isButtonDown(glfwButton);
			}
		});
		Translations.install((key, fallback) -> {
			String text = I18n.translate(key);
			return text.equals(key) && fallback != null ? fallback : text;
		});
		MinecraftClientEvents.TICK_START.register(minecraft -> LegacyClientEvents.startTick());
		MinecraftClientEvents.TICK_END.register(minecraft -> LegacyClientEvents.endTick());
		MinecraftClientEvents.STOP.register(minecraft -> ClientLifecycleEvents.fireStopping());
	}
}
