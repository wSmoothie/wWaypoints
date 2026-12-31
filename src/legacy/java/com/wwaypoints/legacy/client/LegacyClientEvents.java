package com.wwaypoints.legacy.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Client tick and frame events on 1.8.9, in place of Fabric API's: OSL's events and the frame mixin call in here, and the facade is synced
 * first so listeners see the current player, world and screen.
 */
public final class LegacyClientEvents {
	private static final List<Consumer<Minecraft>> START_TICK = new CopyOnWriteArrayList<>();
	private static final List<Consumer<Minecraft>> END_TICK = new CopyOnWriteArrayList<>();

	private LegacyClientEvents() {
	}

	public static void onStartTick(Consumer<Minecraft> listener) {
		START_TICK.add(listener);
	}

	public static void onEndTick(Consumer<Minecraft> listener) {
		END_TICK.add(listener);
	}

	public static void startTick() {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.sync();
		if (minecraft.options != null) minecraft.options.refreshKeyMappings();
		com.wwaypoints.legacy.world.level.block.state.BlockState.startTick();
		if (minecraft.level != null) minecraft.level.startTick();
		LegacyDeathTracker.tick(net.minecraft.client.Minecraft.getInstance(), minecraft.level);
		com.wwaypoints.legacy.fabric.api.client.keybinding.v1.KeyBindingHelper.flush();
		com.wwaypoints.legacy.fabric.api.client.networking.v1.ClientPlayConnectionEvents.check(minecraft);
		for (Consumer<Minecraft> listener : START_TICK) listener.accept(minecraft);
		com.wwaypoints.legacy.LegacyDevHooks.tick();
	}

	public static void endTick() {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.sync();
		for (Consumer<Minecraft> listener : END_TICK) listener.accept(minecraft);
	}

	public static void startFrame() {
		Minecraft.getInstance().sync();
		com.wwaypoints.legacy.gui.screens.LegacyScreenHost.handleFrameInputs();
	}
}
