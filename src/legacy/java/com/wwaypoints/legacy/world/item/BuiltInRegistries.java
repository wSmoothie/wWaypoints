package com.wwaypoints.legacy.world.item;

import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.resource.Identifier;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * 1.8.9 stand-in for Mojang's {@code BuiltInRegistries}, over 1.8.9's item registry. Ids saved by newer versions
 * (after the 1.13 flattening) are looked up through a small alias table and otherwise resolve to air.
 */
public final class BuiltInRegistries {
	public static final ItemRegistry ITEM = new ItemRegistry();
	public static final SoundRegistry SOUND_EVENT = new SoundRegistry();

	/** Sounds by their modern ids, mapped to 1.8.9's names where wWaypoints plays them. */
	public static final class SoundRegistry {
		private static final java.util.Map<String, String> MODERN_TO_LEGACY = java.util.Map.of(
			"block.note_block.pling", "note.pling",
			"entity.experience_orb.pickup", "random.orb",
			"ui.button.click", "gui.button.press");

		private SoundRegistry() {
		}

		public com.wwaypoints.legacy.sounds.SoundEvent get(ResourceLocation id) {
			String legacy = MODERN_TO_LEGACY.get(id.getPath());
			return legacy == null ? null : new com.wwaypoints.legacy.sounds.SoundEvent(legacy);
		}
	}

	private BuiltInRegistries() {
	}

	public static final class ItemRegistry implements Iterable<Item> {
		/**
		 * Newer items 1.8.9 lacks, against the closest 1.8.9 item, so an icon saved on a newer version still shows
		 * something. Renames and variants are in {@link LegacyItemVariants}.
		 */
		private static final Map<String, String> MODERN_TO_LEGACY = Map.ofEntries(
			Map.entry("totem_of_undying", "golden_apple"),
			Map.entry("end_stone_bricks", "end_stone"),
			Map.entry("smooth_stone", "stone_slab"),
			Map.entry("magma_block", "netherrack"));

		private ItemRegistry() {
		}

		Item byLegacyName(String path) {
			net.minecraft.item.Item item = net.minecraft.item.Item.REGISTRY.get(new Identifier("minecraft", path));
			return Item.of(item);
		}

		/**
		 * The id, as 1.8.9 names it ({@code minecraft:air} for air). Items with variants answer with the flattened id
		 * ({@code minecraft:red_wool}), so icons read the same on every version.
		 */
		public ResourceLocation getKey(Item item) {
			if (item == null || item.unwrap() == null) return ResourceLocation.withDefaultNamespace("air");
			if (item.key != null) return item.key;
			Identifier id = net.minecraft.item.Item.REGISTRY.getKey(item.unwrap());
			if (id == null) return ResourceLocation.withDefaultNamespace("air");
			return item.key = key(item, id);
		}

		private static ResourceLocation key(Item item, Identifier id) {
			if ("minecraft".equals(id.getNamespace())) {
				String modern = LegacyItemVariants.modernName(id.getPath(), item.legacyMeta());
				if (modern == null) modern = LegacyItemVariants.renamedModern(id.getPath());
				if (modern != null) return ResourceLocation.withDefaultNamespace(modern);
			}
			return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath());
		}

		public Item get(ResourceLocation id) {
			if (id == null) return Items.AIR;
			if ("minecraft".equals(id.getNamespace())) {
				LegacyItemVariants.Variant variant = LegacyItemVariants.byModern(id.getPath());
				if (variant != null) {
					net.minecraft.item.Item item = net.minecraft.item.Item.REGISTRY.get(new Identifier("minecraft", variant.legacyName()));
					if (item != null) return Item.of(item, variant.meta());
				}
				String renamed = LegacyItemVariants.renamedLegacy(id.getPath());
				if (renamed != null) return byLegacyName(renamed);
			}
			net.minecraft.item.Item item = net.minecraft.item.Item.REGISTRY.get(new Identifier(id.getNamespace(), id.getPath()));
			if (item == null && "minecraft".equals(id.getNamespace())) {
				String legacy = MODERN_TO_LEGACY.get(id.getPath());
				if (legacy != null) item = net.minecraft.item.Item.REGISTRY.get(new Identifier("minecraft", legacy));
			}
			return Item.of(item);
		}

		public Item getValue(ResourceLocation id) {
			return get(id);
		}

		public java.util.Optional<Item> getOptional(ResourceLocation id) {
			Item item = get(id);
			return item.unwrap() == null ? java.util.Optional.empty() : java.util.Optional.of(item);
		}

		public boolean containsKey(ResourceLocation id) {
			return get(id).unwrap() != null;
		}

		public Set<ResourceLocation> keySet() {
			Set<ResourceLocation> keys = new LinkedHashSet<>();
			for (Item item : this) keys.add(getKey(item));
			return keys;
		}

		@Override
		public Iterator<Item> iterator() {
			List<Item> items = new ArrayList<>();
			for (net.minecraft.item.Item item : net.minecraft.item.Item.REGISTRY) {
				String name = Item.legacyName(item);
				if (name != null && LegacyItemVariants.isAlias(name)) continue;
				if (name != null && LegacyItemVariants.hasVariants(name)) {
					for (int meta : LegacyItemVariants.metas(name)) items.add(Item.of(item, meta));
				} else {
					items.add(Item.of(item));
				}
			}
			return items.iterator();
		}

		public Stream<Item> stream() {
			return StreamSupport.stream(spliterator(), false);
		}
	}
}
