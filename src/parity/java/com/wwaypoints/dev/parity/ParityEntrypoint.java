package com.wwaypoints.dev.parity;

import net.minecraft.client.Minecraft;

//? if fabric {
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Development-only loader entrypoint for the version comparison. */
public final class ParityEntrypoint implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(ParityRunner::tick);
	}
}
//?} else if neoforge {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
//? if <1.20.5
import net.neoforged.fml.javafmlmod.FMLJavaModLoadingContext;
import net.neoforged.neoforge.common.NeoForge;
//? if >=1.20.5
import net.neoforged.neoforge.client.event.ClientTickEvent;
//? if <1.20.5
import net.neoforged.neoforge.event.TickEvent;

@Mod(ParityEntrypoint.MOD_ID)
public final class ParityEntrypoint {
	static final String MOD_ID = "wwaypoints_parity";

	//? if >=1.20.5
	public ParityEntrypoint(IEventBus modBus) { register(); }
	//? if <1.20.5
	//public ParityEntrypoint() { register(); }

	private static void register() {
		NeoForge.EVENT_BUS.addListener(ParityEntrypoint::onTick);
	}

	//? if >=1.20.5
	private static void onTick(ClientTickEvent.Post event) { ParityRunner.tick(Minecraft.getInstance()); }
	//? if <1.20.5
	//private static void onTick(TickEvent.ClientTickEvent event) { if (event.phase == TickEvent.Phase.END) ParityRunner.tick(Minecraft.getInstance()); }
}
*///?} else if forge {
/*import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
//? if <1.21.6
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ParityEntrypoint.MOD_ID)
public final class ParityEntrypoint {
	static final String MOD_ID = "wwaypoints_parity";

	//? if <1.20.5 || =1.21 {
	/^public ParityEntrypoint() { register(); }
	^///?} else if <1.21.6 {
	/^public ParityEntrypoint(FMLJavaModLoadingContext context) { register(); }
	^///?} else {
	public ParityEntrypoint(FMLJavaModLoadingContext context) { register(); }
	//?}

	private static void register() {
		//? if <1.21.6
		MinecraftForge.EVENT_BUS.addListener(ParityEntrypoint::onTick);
		//? if >=1.21.6
		TickEvent.ClientTickEvent.Post.BUS.addListener(ParityEntrypoint::onTick);
	}

	//? if <1.21.6 {
	/^private static void onTick(TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.END) ParityRunner.tick(Minecraft.getInstance());
	}
	^///?} else {
	private static void onTick(TickEvent.ClientTickEvent.Post event) { ParityRunner.tick(Minecraft.getInstance()); }
	//?}
}
*///?}
