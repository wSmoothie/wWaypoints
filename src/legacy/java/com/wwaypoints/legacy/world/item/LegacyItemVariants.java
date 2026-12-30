package com.wwaypoints.legacy.world.item;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Item ids after the 1.13 flattening, against 1.8.9's item plus metadata. 1.8.9 tells red wool from white wool only
 * by metadata; waypoint icons are saved and shared by their flattened id, so both directions are needed.
 */
final class LegacyItemVariants {
	record Variant(String legacyName, int meta) {
	}

	private static final String[] COLOURS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
		"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
	private static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};

	/** Flattened path to 1.8.9 item and metadata. */
	private static final Map<String, Variant> BY_MODERN = new LinkedHashMap<>();
	/** 1.8.9 item name and metadata back to the flattened path. */
	private static final Map<Variant, String> BY_LEGACY = new HashMap<>();
	/** 1.8.9 item names that have variants, with their metadata in listing order. */
	private static final Map<String, List<Integer>> FAMILIES = new LinkedHashMap<>();
	/** 1.8.9 item names that were only renamed (one item either side), against the flattened name. */
	private static final Map<String, String> RENAMED = new HashMap<>();
	private static final Map<String, String> RENAMED_BACK = new HashMap<>();

	static {
		for (int i = 0; i < COLOURS.length; i++) {
			add(COLOURS[i] + "_wool", "wool", i);
			add(COLOURS[i] + "_terracotta", "stained_hardened_clay", i);
			add(COLOURS[i] + "_stained_glass", "stained_glass", i);
			add(COLOURS[i] + "_stained_glass_pane", "stained_glass_pane", i);
			add(COLOURS[i] + "_carpet", "carpet", i);
		}
		String[] dyes = {"ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye", "cyan_dye",
			"light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye",
			"orange_dye", "bone_meal"};
		for (int i = 0; i < dyes.length; i++) add(dyes[i], "dye", i);
		for (int i = 0; i < WOODS.length; i++) {
			add(WOODS[i] + "_planks", "planks", i);
			add(WOODS[i] + "_sapling", "sapling", i);
			add(WOODS[i] + "_log", i < 4 ? "log" : "log2", i % 4);
			add(WOODS[i] + "_leaves", i < 4 ? "leaves" : "leaves2", i % 4);
		}
		names("stone", "stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite");
		names("dirt", "dirt", "coarse_dirt", "podzol");
		names("sand", "sand", "red_sand");
		names("sandstone", "sandstone", "chiseled_sandstone", "cut_sandstone");
		names("red_sandstone", "red_sandstone", "chiseled_red_sandstone", "cut_red_sandstone");
		names("stonebrick", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks");
		names("red_flower", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip",
			"pink_tulip", "oxeye_daisy");
		names("yellow_flower", "dandelion");
		names("double_plant", "sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony");
		add("short_grass", "tallgrass", 1);
		add("fern", "tallgrass", 2);
		names("prismarine", "prismarine", "prismarine_bricks", "dark_prismarine");
		names("quartz_block", "quartz_block", "chiseled_quartz_block", "quartz_pillar");
		names("golden_apple", "golden_apple", "enchanted_golden_apple");
		names("coal", "coal", "charcoal");
		names("fish", "cod", "salmon", "tropical_fish", "pufferfish");
		names("cooked_fish", "cooked_cod", "cooked_salmon");
		names("skull", "skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head");
		names("sponge", "sponge", "wet_sponge");
		names("anvil", "anvil", "chipped_anvil", "damaged_anvil");
		names("cobblestone_wall", "cobblestone_wall", "mossy_cobblestone_wall");
		names("stone_slab", "smooth_stone_slab", "sandstone_slab", "petrified_oak_slab", "cobblestone_slab", "brick_slab",
			"stone_brick_slab", "nether_brick_slab", "quartz_slab");
		for (int i = 0; i < WOODS.length; i++) add(WOODS[i] + "_slab", "wooden_slab", i);
		names("stone_slab2", "red_sandstone_slab");
		names("monster_egg", "infested_stone", "infested_cobblestone", "infested_stone_bricks", "infested_mossy_stone_bricks",
			"infested_cracked_stone_bricks", "infested_chiseled_stone_bricks");
		// banners count their base colour the dye way round: 0 is black, 15 white
		for (int i = 0; i < COLOURS.length; i++) add(COLOURS[i] + "_banner", "banner", 15 - i);

		rename("grass", "grass_block");
		rename("bed", "red_bed");
		rename("web", "cobweb");
		rename("reeds", "sugar_cane");
		rename("deadbush", "dead_bush");
		rename("waterlily", "lily_pad");
		rename("lit_pumpkin", "jack_o_lantern");
		rename("golden_rail", "powered_rail");
		rename("quartz_ore", "nether_quartz_ore");
		rename("hardened_clay", "terracotta");
		rename("mob_spawner", "spawner");
		rename("sign", "oak_sign");
		rename("wooden_door", "oak_door");
		rename("fence", "oak_fence");
		rename("fence_gate", "oak_fence_gate");
		rename("trapdoor", "oak_trapdoor");
		rename("wooden_pressure_plate", "oak_pressure_plate");
		rename("wooden_button", "oak_button");
		rename("boat", "oak_boat");
		rename("stone_stairs", "cobblestone_stairs");
		rename("brick_block", "bricks");
		rename("noteblock", "note_block");
		rename("slime", "slime_block");
		// these three pairs swap a name, so a lookup must try the rename before the name itself
		rename("snow", "snow_block");
		rename("snow_layer", "snow");
		rename("melon_block", "melon");
		rename("melon", "melon_slice");
		rename("nether_brick", "nether_bricks");
		rename("netherbrick", "nether_brick");
		rename("speckled_melon", "glistering_melon_slice");
		rename("fireworks", "firework_rocket");
		rename("firework_charge", "firework_star");
		for (String disc : new String[]{"13", "cat", "blocks", "chirp", "far", "mall", "mellohi", "stal", "strad", "ward", "11", "wait"})
			rename("record_" + disc, "music_disc_" + disc);
		// no lit furnace item anymore: it saves as the furnace, and the furnace still loads as the furnace
		RENAMED.put("lit_furnace", "furnace");

		// spawn eggs carry the mob's numeric entity id
		Object[] eggs = {50, "creeper", 51, "skeleton", 52, "spider", 54, "zombie", 55, "slime", 56, "ghast",
			57, "zombified_piglin", 58, "enderman", 59, "cave_spider", 60, "silverfish", 61, "blaze", 62, "magma_cube",
			65, "bat", 66, "witch", 67, "endermite", 68, "guardian", 90, "pig", 91, "sheep", 92, "cow", 93, "chicken",
			94, "squid", 95, "wolf", 96, "mooshroom", 98, "ocelot", 100, "horse", 101, "rabbit", 120, "villager"};
		for (int i = 0; i < eggs.length; i += 2) add(eggs[i + 1] + "_spawn_egg", "spawn_egg", (Integer) eggs[i]);
	}

	private static void rename(String legacyName, String modern) {
		RENAMED.put(legacyName, modern);
		RENAMED_BACK.put(modern, legacyName);
	}

	/** The flattened name of a 1.8.9 item that was only renamed, or {@code null}. */
	static String renamedModern(String legacyName) {
		return RENAMED.get(legacyName);
	}

	/** Whether a 1.8.9 item only stands in for another (the lit furnace), so lists leave it out. */
	static boolean isAlias(String legacyName) {
		String modern = RENAMED.get(legacyName);
		return modern != null && !legacyName.equals(RENAMED_BACK.get(modern));
	}

	/** The 1.8.9 name of a renamed item, from its flattened name, or {@code null}. */
	static String renamedLegacy(String modern) {
		return RENAMED_BACK.get(modern);
	}

	private LegacyItemVariants() {
	}

	private static void names(String legacyName, String... modern) {
		for (int meta = 0; meta < modern.length; meta++) add(modern[meta], legacyName, meta);
	}

	private static void add(String modern, String legacyName, int meta) {
		Variant variant = new Variant(legacyName, meta);
		BY_MODERN.putIfAbsent(modern, variant);
		BY_LEGACY.putIfAbsent(variant, modern);
		FAMILIES.computeIfAbsent(legacyName, key -> new java.util.ArrayList<>()).add(meta);
	}

	static Variant byModern(String path) {
		return BY_MODERN.get(path);
	}

	static String modernName(String legacyName, int meta) {
		return BY_LEGACY.get(new Variant(legacyName, meta));
	}

	static boolean hasVariants(String legacyName) {
		return FAMILIES.containsKey(legacyName);
	}

	static List<Integer> metas(String legacyName) {
		return FAMILIES.getOrDefault(legacyName, List.of());
	}
}
