package com.wwaypoints.legacy.world.item;

//? if ornithe {
/*import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Flattened ids against 1.8.9 item + metadata: every entry must round-trip, or icons would change colour on the way.
class LegacyItemVariantsTest {
	@Test
	void colourFamiliesUseVanillaMetadataOrder() {
		assertEquals(new LegacyItemVariants.Variant("wool", 14), LegacyItemVariants.byModern("red_wool"));
		assertEquals(new LegacyItemVariants.Variant("wool", 8), LegacyItemVariants.byModern("light_gray_wool"));
		assertEquals(new LegacyItemVariants.Variant("stained_hardened_clay", 11), LegacyItemVariants.byModern("blue_terracotta"));
		assertEquals("black_carpet", LegacyItemVariants.modernName("carpet", 15));
		assertEquals("bone_meal", LegacyItemVariants.modernName("dye", 15));
		assertEquals("lapis_lazuli", LegacyItemVariants.modernName("dye", 4));
	}

	@Test
	void woodsSplitAcrossTheSecondLogAndLeavesBlocks() {
		assertEquals(new LegacyItemVariants.Variant("log", 2), LegacyItemVariants.byModern("birch_log"));
		assertEquals(new LegacyItemVariants.Variant("log2", 1), LegacyItemVariants.byModern("dark_oak_log"));
		assertEquals(new LegacyItemVariants.Variant("leaves2", 0), LegacyItemVariants.byModern("acacia_leaves"));
		assertEquals(new LegacyItemVariants.Variant("planks", 5), LegacyItemVariants.byModern("dark_oak_planks"));
	}

	@Test
	void everyEntryRoundTrips() {
		Set<String> seen = new HashSet<>();
		for (String family : List.of("wool", "stained_hardened_clay", "stained_glass", "stained_glass_pane", "carpet", "dye", "planks",
			"sapling", "log", "log2", "leaves", "leaves2", "stone", "dirt", "sand", "sandstone", "red_sandstone", "stonebrick",
			"red_flower", "yellow_flower", "double_plant", "tallgrass", "prismarine", "quartz_block", "golden_apple", "coal",
			"fish", "cooked_fish", "skull", "sponge", "anvil", "cobblestone_wall", "stone_slab", "wooden_slab", "stone_slab2",
			"monster_egg", "banner", "spawn_egg")) {
			assertTrue(LegacyItemVariants.hasVariants(family), family);
			for (int meta : LegacyItemVariants.metas(family)) {
				String modern = LegacyItemVariants.modernName(family, meta);
				assertTrue(seen.add(modern), "two variants share " + modern);
				assertEquals(new LegacyItemVariants.Variant(family, meta), LegacyItemVariants.byModern(modern), modern);
			}
		}
	}

	@Test
	void slabsInfestedBlocksAndBannersUseVanillaMetadata() {
		assertEquals(new LegacyItemVariants.Variant("stone_slab", 7), LegacyItemVariants.byModern("quartz_slab"));
		assertEquals(new LegacyItemVariants.Variant("wooden_slab", 2), LegacyItemVariants.byModern("birch_slab"));
		assertEquals(new LegacyItemVariants.Variant("monster_egg", 2), LegacyItemVariants.byModern("infested_stone_bricks"));
		assertEquals(new LegacyItemVariants.Variant("banner", 0), LegacyItemVariants.byModern("black_banner"));
		assertEquals("white_banner", LegacyItemVariants.modernName("banner", 15));
		assertEquals(new LegacyItemVariants.Variant("spawn_egg", 50), LegacyItemVariants.byModern("creeper_spawn_egg"));
		assertEquals("zombified_piglin_spawn_egg", LegacyItemVariants.modernName("spawn_egg", 57));
	}

	@Test
	void renamesRoundTripAndSwappedNamesStayApart() {
		assertEquals("cobweb", LegacyItemVariants.renamedModern("web"));
		assertEquals("web", LegacyItemVariants.renamedLegacy("cobweb"));
		assertEquals("music_disc_cat", LegacyItemVariants.renamedModern("record_cat"));
		// 1.8.9's snow is the full block and its melon the slice; the flattened names point elsewhere
		assertEquals("snow_layer", LegacyItemVariants.renamedLegacy("snow"));
		assertEquals("snow", LegacyItemVariants.renamedLegacy("snow_block"));
		assertEquals("melon_block", LegacyItemVariants.renamedLegacy("melon"));
		assertEquals("netherbrick", LegacyItemVariants.renamedLegacy("nether_brick"));
		assertNull(LegacyItemVariants.renamedModern("diamond"));
		// one way only: the furnace must keep loading as the furnace
		assertEquals("furnace", LegacyItemVariants.renamedModern("lit_furnace"));
		assertNull(LegacyItemVariants.renamedLegacy("furnace"));
		assertTrue(LegacyItemVariants.isAlias("lit_furnace"));
		assertFalse(LegacyItemVariants.isAlias("web"));
		assertFalse(LegacyItemVariants.isAlias("furnace"));
		for (String legacy : List.of("grass", "bed", "reeds", "lit_pumpkin", "snow", "snow_layer", "melon", "melon_block",
			"nether_brick", "netherbrick", "record_11")) {
			String modern = LegacyItemVariants.renamedModern(legacy);
			assertEquals(legacy, LegacyItemVariants.renamedLegacy(modern), legacy);
			assertFalse(LegacyItemVariants.hasVariants(legacy), legacy);
		}
	}

	@Test
	void unknownNamesStayUnmapped() {
		assertNull(LegacyItemVariants.byModern("netherite_block"));
		assertNull(LegacyItemVariants.modernName("wool", 16));
		assertFalse(LegacyItemVariants.hasVariants("diamond"));
	}
}
*///?}
