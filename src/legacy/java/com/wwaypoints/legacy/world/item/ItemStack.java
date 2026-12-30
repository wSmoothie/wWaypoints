package com.wwaypoints.legacy.world.item;

/**
 * 1.8.9 stand-in for Mojang's {@code ItemStack}: wraps the game's stack. 1.8.9 has no "empty stack" object, so an
 * empty stand-in wraps {@code null}.
 */
public final class ItemStack {
	public static final ItemStack EMPTY = new ItemStack((net.minecraft.item.ItemStack) null);

	private final net.minecraft.item.ItemStack stack;

	public ItemStack(net.minecraft.item.ItemStack stack) {
		this.stack = stack;
	}

	public ItemStack(Item item) {
		this(item, 1);
	}

	/** A variant (red wool) becomes 1.8.9's item with that metadata. */
	public ItemStack(Item item, int count) {
		this(item == null || item.unwrap() == null ? null : new net.minecraft.item.ItemStack(item.unwrap(), count, item.legacyMeta()));
	}

	public Item getItem() {
		return stack == null ? Item.AIR : Item.of(stack.getItem(), stack.getMetadata());
	}

	public boolean is(Item item) {
		return getItem().equals(item);
	}

	public com.wwaypoints.legacy.network.chat.Component getHoverName() {
		return stack == null ? com.wwaypoints.legacy.network.chat.Component.literal("Air")
			: com.wwaypoints.legacy.network.chat.Component.literal(stack.getHoverName());
	}

	/** 1.8.9 food is its own item class. */
	public boolean isEdible() {
		return stack != null && stack.getItem() instanceof net.minecraft.item.FoodItem;
	}

	public com.wwaypoints.legacy.nbt.CompoundTag getTag() {
		return stack == null || stack.getNbt() == null ? null : new com.wwaypoints.legacy.nbt.CompoundTag(stack.getNbt());
	}

	public static ItemStack of(net.minecraft.item.ItemStack stack) {
		return stack == null ? EMPTY : new ItemStack(stack);
	}

	public net.minecraft.item.ItemStack unwrap() {
		return stack;
	}

	public boolean isEmpty() {
		return stack == null || stack.getItem() == null || stack.size <= 0;
	}

	public int getCount() {
		return stack == null ? 0 : stack.size;
	}

	public ItemStack copy() {
		return stack == null ? EMPTY : new ItemStack(stack.copy());
	}
}
