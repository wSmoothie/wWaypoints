package com.wwaypoints.legacy.gui.screens.inventory;

import com.wwaypoints.legacy.gui.screens.VanillaScreen;
import com.wwaypoints.legacy.world.item.ItemStack;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;

import java.util.ArrayList;
import java.util.List;

/** 1.8.9's container screens (chests, inventories, ...), wrapped (see {@link VanillaScreen}). */
public final class AbstractContainerScreen<T> extends VanillaScreen {
	private final InventoryMenuScreen screen;

	public AbstractContainerScreen(InventoryMenuScreen screen) {
		super(screen);
		this.screen = screen;
	}

	public Menu getMenu() {
		return new Menu(screen.menu);
	}

	/** Mojang's container menu: its id and slots. */
	public static final class Menu {
		public final int containerId;
		public final List<Slot> slots;

		Menu(net.minecraft.inventory.menu.InventoryMenu menu) {
			this.containerId = menu.networkId;
			List<Slot> slots = new ArrayList<>();
			for (net.minecraft.inventory.slot.InventorySlot slot : menu.slots) slots.add(new Slot(slot));
			this.slots = slots;
		}
	}

	/** One slot and what it holds. */
	public static final class Slot {
		public final int index;
		private final net.minecraft.inventory.slot.InventorySlot slot;

		Slot(net.minecraft.inventory.slot.InventorySlot slot) {
			this.slot = slot;
			this.index = slot.index;
		}

		public ItemStack getItem() {
			return ItemStack.of(slot.getItem());
		}

		public boolean hasItem() {
			return slot.getItem() != null;
		}
	}
}
