package com.wwaypoints.legacy.world.item;

import com.wwaypoints.legacy.network.chat.Component;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.8.9 stand-in for Mojang's {@code Item}, wrapping the game's item ({@code null} is air). Where newer versions have
 * separate items (red wool, birch planks), 1.8.9 has one item with metadata; such a variant carries its metadata
 * ({@link #NO_VARIANT} otherwise), see {@link LegacyItemVariants}.
 */
public class Item {
	static final int NO_VARIANT = -1;
	private static final Map<net.minecraft.item.Item, Item> WRAPPED = new ConcurrentHashMap<>();
	private static final Map<VariantKey, Item> VARIANTS = new ConcurrentHashMap<>();
	static final Item AIR = new Item(null, NO_VARIANT);

	private final net.minecraft.item.Item item;
	private final int meta;
	// BuiltInRegistries' answer, which never changes once the item is registered
	com.wwaypoints.legacy.resources.ResourceLocation key;

	Item(net.minecraft.item.Item item, int meta) {
		this.item = item;
		this.meta = meta;
	}

	public static Item of(net.minecraft.item.Item item) {
		if (item == null) return AIR;
		return WRAPPED.computeIfAbsent(item, i -> create(i, NO_VARIANT));
	}

	/** The variant for 1.8.9 metadata when the flattened world names it, else the item itself. */
	public static Item of(net.minecraft.item.Item item, int meta) {
		if (item == null) return AIR;
		String name = legacyName(item);
		if (name == null || LegacyItemVariants.modernName(name, meta) == null) return of(item);
		return VARIANTS.computeIfAbsent(new VariantKey(item, meta), key -> create(item, meta));
	}

	private record VariantKey(net.minecraft.item.Item item, int meta) {
	}

	private static Item create(net.minecraft.item.Item item, int meta) {
		return item instanceof net.minecraft.item.BlockItem block ? new BlockItem(block, meta) : new Item(item, meta);
	}

	static String legacyName(net.minecraft.item.Item item) {
		net.minecraft.resource.Identifier id = net.minecraft.item.Item.REGISTRY.getKey(item);
		return id == null || !"minecraft".equals(id.getNamespace()) ? null : id.getPath();
	}

	public net.minecraft.item.Item unwrap() {
		return item;
	}

	/** The 1.8.9 metadata for a stack of this item (0 for an item without variants). */
	public int legacyMeta() {
		return meta == NO_VARIANT ? 0 : meta;
	}

	/** False for the few items 1.8.9 registers without a model, such as farmland; they draw as a purple and black block. */
	public boolean hasPicture() {
		net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
		if (item == null || game == null || game.getItemRenderer() == null) return true;
		var models = game.getItemRenderer().getModelShaper();
		return models.getModel(new net.minecraft.item.ItemStack(item, 1, legacyMeta())) != models.getManager().getMissingModel();
	}

	boolean isVariant() {
		return meta != NO_VARIANT;
	}

	public Component getDescription() {
		if (item == null) return Component.literal("Air");
		return Component.literal(item.getName(new net.minecraft.item.ItemStack(item, 1, legacyMeta())));
	}

	public String getDescriptionId() {
		return item == null ? "block.minecraft.air" : item.getTranslationKey(new net.minecraft.item.ItemStack(item, 1, legacyMeta()));
	}

	public ItemStack getDefaultInstance() {
		return new ItemStack(this);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Item that && Objects.equals(that.item, item) && that.legacyMeta() == legacyMeta();
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(item) * 31 + legacyMeta();
	}

	@Override
	public String toString() {
		return String.valueOf(BuiltInRegistries.ITEM.getKey(this));
	}
}
