package com.wwaypoints.legacy.world.item;

/** 1.8.9 stand-in for Mojang's {@code Items}: the ones wWaypoints names, by their 1.8.9 ids. */
public final class Items {
	public static final Item AIR = Item.AIR;
	public static final Item GRASS_BLOCK = BuiltInRegistries.ITEM.byLegacyName("grass");
	public static final Item WATER_BUCKET = BuiltInRegistries.ITEM.byLegacyName("water_bucket");
	public static final Item LAVA_BUCKET = BuiltInRegistries.ITEM.byLegacyName("lava_bucket");
	public static final Item WOODEN_PICKAXE = BuiltInRegistries.ITEM.byLegacyName("wooden_pickaxe");
	/** No totem in 1.8.9; the golden apple is the closest icon. */
	public static final Item TOTEM_OF_UNDYING = BuiltInRegistries.ITEM.byLegacyName("golden_apple");
	public static final Item NETHERRACK = BuiltInRegistries.ITEM.byLegacyName("netherrack");
	public static final Item END_STONE = BuiltInRegistries.ITEM.byLegacyName("end_stone");
	public static final Item COMMAND_BLOCK = BuiltInRegistries.ITEM.byLegacyName("command_block");

	private Items() {
	}
}
