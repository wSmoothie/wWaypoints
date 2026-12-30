//? if !ornithe {
package com.wwaypoints.client.hoplite;

import com.wwaypoints.client.compat.CompatScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
//? if <26.1
import net.minecraft.world.inventory.ClickType;
//? if >=1.20.5
import net.minecraft.core.component.DataComponents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Owns only a correlated Hoplite menu response; never replaces a user's open container. */
final class HopliteMenuScan {
	private static String requested = "";
	private static long deadline, readAfter;
	private static Screen origin;
	private static AbstractContainerMenu hidden;
	private static int visibleContainer = -1;
	private static Runnable done;
	private static final Set<String> collected = new HashSet<>();
	private static final Set<String> pages = new HashSet<>();
	private static String visibleSnapshot = "";
	private static int completedContainer = -1;
	private static long ignorePartyMenusUntil;
	private HopliteMenuScan() { }
	static Screen backgroundScreen() {
		Screen screen = com.wwaypoints.client.compat.ClientScreenCompat.screen(Minecraft.getInstance());
		return screen instanceof CompatScreen ? screen : null;
	}
	static void content(int id) { completedContainer = id; }
	static boolean suppressSound() { return requested.equals("friends") && hidden != null; }
	static void cancelPartyScan() {
		if (!requested.equals("party")) return;
		ignorePartyMenusUntil = System.currentTimeMillis() + 5_000;
		finish(false);
	}

	static boolean start(String kind, Runnable callback) {
		Minecraft mc = Minecraft.getInstance();
		if (!requested.isEmpty() || mc.player == null || mc.getConnection() == null
			|| backgroundScreen() == null || mc.player.containerMenu != mc.player.inventoryMenu) return false;
		requested = kind;
		origin = com.wwaypoints.client.compat.ClientScreenCompat.screen(mc);
		done = callback;
		deadline = System.currentTimeMillis() + 10_000;
		collected.clear(); pages.clear();
		mc.getConnection().sendCommand(kind.equals("friends") ? "friends list" : "party");
		return true;
	}

	static boolean open(ClientboundOpenScreenPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		String title = packet.getTitle().getString();
		int containerId = packet.getContainerId();
		var menuType = packet.getType();
		if (HoplitePartyIntegration.active() && requested.isEmpty() && mc.isSameThread()
			&& System.currentTimeMillis() < ignorePartyMenusUntil && HopliteMenuTitles.party(title)) {
			// A late scan response is safe to hide only while our own screen is still
			// blocking movement. During gameplay, let vanilla show the inventory.
			if (com.wwaypoints.client.compat.ClientScreenCompat.screen(mc) instanceof CompatScreen) {
				if (mc.getConnection() != null) mc.getConnection().send(new ServerboundContainerClosePacket(containerId));
				return true;
			}
			return false;
		}
		if (!HoplitePartyIntegration.active() || requested.isEmpty() || !mc.isSameThread()) return false;
		boolean match = requested.equals("friends") ? HopliteMenuTitles.friends(title) : HopliteMenuTitles.party(title);
		if (!match) { finish(false); return false; }
		Screen current = com.wwaypoints.client.compat.ClientScreenCompat.screen(mc);
		if (current != origin || mc.player == null) {
			boolean safeToSuppress = current instanceof CompatScreen;
			finish(false);
			if (safeToSuppress && mc.getConnection() != null)
				mc.getConnection().send(new ServerboundContainerClosePacket(containerId));
			return safeToSuppress;
		}
		if (!(origin instanceof CompatScreen)) {
			// Outside wWaypoints, the server inventory must remain visible so vanilla
			// blocks movement for exactly as long as the server considers it open.
			visibleContainer = containerId;
			completedContainer = -1;
			readAfter = System.currentTimeMillis() + (requested.equals("party") ? 0 : 350);
			return false;
		}
		hidden = menuType.create(containerId, mc.player.getInventory());
		completedContainer = -1;
		mc.player.containerMenu = hidden;
		readAfter = System.currentTimeMillis() + (requested.equals("party") ? 0 : 350);
		return true;
	}

	static boolean closed(int id) {
		if (visibleContainer == id) {
			finish(false);
			return false;
		}
		if (hidden == null || hidden.containerId != id) return false;
		finish(false);
		return true;
	}

	static boolean system(String text) {
		if (requested.isEmpty()) return false;
		if (text.equals("You are not in a party!") || text.equals("You are not the leader of this party!")) {
			boolean own = requested.equals("party");
			finish(false);
			return own;
		}
		return false;
	}

	static void tick(Minecraft mc) {
		if (!HoplitePartyIntegration.active()) { finish(false); visibleSnapshot = ""; return; }
		if (requested.isEmpty()) {
			if (com.wwaypoints.client.compat.ClientScreenCompat.screen(mc) instanceof AbstractContainerScreen<?> container && container.getMenu().containerId == completedContainer) {
				List<Item> items = items(container.getMenu());
				String value = items.toString();
				if (!value.equals(visibleSnapshot)) { visibleSnapshot = value; observe(items, false); }
			} else visibleSnapshot = "";
			return;
		}
		if (System.currentTimeMillis() >= deadline || mc.player == null) { finish(false); return; }
		AbstractContainerMenu menu;
		if (visibleContainer >= 0) {
			Screen screen = com.wwaypoints.client.compat.ClientScreenCompat.screen(mc);
			if (!(screen instanceof AbstractContainerScreen<?> container) || container.getMenu().containerId != visibleContainer) {
				finish(false);
				return;
			}
			menu = container.getMenu();
		} else {
			if (com.wwaypoints.client.compat.ClientScreenCompat.screen(mc) != origin) { finish(false); return; }
			menu = hidden;
		}
		if (menu == null || menu.containerId != completedContainer || System.currentTimeMillis() < readAfter) return;
		List<Item> items = items(menu);
		if (items.isEmpty()) return;
		boolean friends = isFriends(items);
		boolean party = isParty(items);
		if (!(requested.equals("friends") ? friends : party)) return;
		String signature = items.stream().map(item -> item.slot + ":" + item.name).toList().toString();
		if (!pages.add(signature)) return;
		observe(items, true);
		Item next = items.stream().filter(item -> item.name.equals("Next Page")).findFirst().orElse(null);
		boolean reachedOfflineFriends = friends && items.stream().anyMatch(HopliteMenuScan::isOfflineFriend);
		if (friends && !reachedOfflineFriends && next != null && pages.size() < 30 && mc.gameMode != null) {
			//? if >=26.1 {
			/*mc.gameMode.handleContainerInput(menu.containerId, next.slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, mc.player);
			*///?} else {
			mc.gameMode.handleInventoryMouseClick(menu.containerId, next.slot, 0, ClickType.PICKUP, mc.player);
			//?}
			readAfter = System.currentTimeMillis() + 450;
		} else finish(true);
	}

	private static boolean isFriends(List<Item> items) {
		return items.stream().anyMatch(i -> i.name.equals("Friends List"))
			&& items.stream().anyMatch(i -> i.lore.stream().anyMatch(l -> l.contains("This shows all of your friends")));
	}
	private static boolean isParty(List<Item> items) {
		return items.stream().anyMatch(i -> i.lore.stream().anyMatch(l -> l.equals("Parties are cross-network and allow")));
	}
	private static boolean isFriend(Item item) {
		return item.lore.stream().anyMatch(line -> line.contains("Click to Remove Friend"));
	}
	private static boolean isOfflineFriend(Item item) {
		return isFriend(item) && item.lore.stream().anyMatch(line -> line.equals("Offline"));
	}
	private static void observe(List<Item> items, boolean scanning) {
		if (isFriends(items)) {
			Set<String> names = new HashSet<>();
			for (Item item : items) if (isFriend(item) && item.lore.stream().anyMatch(line -> line.equals("Online"))) {
				String name = HoplitePartyState.username(item.name);
				if (!name.isBlank()) names.add(name.toLowerCase(java.util.Locale.ROOT));
			}
			if (scanning) collected.addAll(names); else HoplitePartyIntegration.observeFriends(names, false);
		}
		if (isParty(items)) {
			List<HoplitePartyState.Member> roster = new ArrayList<>();
			for (Item item : items) if (item.lore.stream().anyMatch(l -> l.startsWith("Status:"))) {
				String name = HoplitePartyState.username(item.name);
				if (!name.isBlank()) roster.add(new HoplitePartyState.Member(name, item.name.indexOf('\ue311') >= 0));
			}
			// A correlated scan of the party menu is authoritative even when it contains
			// no member heads. That empty result confirms a completed disband.
			if (scanning || !roster.isEmpty()) HoplitePartyIntegration.roster(roster);
		}
	}
	private static List<Item> items(AbstractContainerMenu menu) {
		List<Item> result = new ArrayList<>();
		for (int index = 0; index < Math.max(0, menu.slots.size() - 36); index++) {
			var stack = menu.slots.get(index).getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = new ArrayList<>();
			//? if >=1.20.5 {
			var data = stack.get(DataComponents.LORE);
			if (data != null) for (var line : data.lines()) lore.add(HoplitePartyState.normalize(line.getString()));
			//?} else {
			/*if (stack.getTag() != null) {
				var lines = stack.getTag().getCompound("display").getList("Lore", 8);
				for (int n = 0; n < lines.size(); n++) {
					try { var line = net.minecraft.network.chat.Component.Serializer.fromJson(lines.getString(n));
						if (line != null) lore.add(HoplitePartyState.normalize(line.getString()));
					} catch (RuntimeException ignored) { }
				}
			}
			*///?}
			result.add(new Item(index, stack.getHoverName().getString(), lore));
		}
		return result;
	}
	private static void finish(boolean success) {
		if (requested.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		if (!success && requested.equals("party")) ignorePartyMenusUntil = System.currentTimeMillis() + 5_000;
		if (success && requested.equals("friends")) HoplitePartyIntegration.observeFriends(Set.copyOf(collected), true);
		if (hidden != null && mc.player != null && mc.player.containerMenu == hidden) {
			if (mc.getConnection() != null) mc.getConnection().send(new ServerboundContainerClosePacket(hidden.containerId));
			mc.player.containerMenu = mc.player.inventoryMenu;
		}
		Runnable callback = done;
		requested = ""; hidden = null; visibleContainer = -1; done = null; collected.clear(); pages.clear();
		if (callback != null) mc.execute(callback);
	}
	private record Item(int slot, String name, List<String> lore) { }
}
//?} else {
/*package com.wwaypoints.client.hoplite;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

// 1.8.9: Hoplite runs on newer versions only, so there are no Hoplite menus to scan
final class HopliteMenuScan {
	private HopliteMenuScan() {
	}

	static Screen backgroundScreen() {
		return null;
	}

	static void content(int id) {
	}

	static boolean suppressSound() {
		return false;
	}

	static void cancelPartyScan() {
	}

	static boolean start(String kind, Runnable callback) {
		return false;
	}

	static boolean open(ClientboundOpenScreenPacket packet) {
		return false;
	}

	static boolean closed(int id) {
		return false;
	}

	static boolean system(String text) {
		return false;
	}

	static void tick(Minecraft mc) {
	}
}
*///?}
