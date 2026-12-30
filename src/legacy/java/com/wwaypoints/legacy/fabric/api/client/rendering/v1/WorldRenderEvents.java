package com.wwaypoints.legacy.fabric.api.client.rendering.v1;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for Fabric API's world render events on Ornithe; the 1.8.9 render mixin fires them. */
public final class WorldRenderEvents {
	public static final Event<Last> LAST = new Event<>();
	public static final Event<Last> AFTER_TRANSLUCENT = new Event<>();
	public static final Event<Last> AFTER_ENTITIES = new Event<>();
	public static final Event<Last> END = new Event<>();
	public static final Event<BeforeBlockOutline> BEFORE_BLOCK_OUTLINE = new Event<>();

	private WorldRenderEvents() {
	}

	@FunctionalInterface
	public interface Last {
		void onLast(WorldRenderContext context);
	}

	@FunctionalInterface
	public interface BeforeBlockOutline {
		/** False hides the vanilla block outline this frame. */
		boolean beforeBlockOutline(WorldRenderContext context, Object hitResult);
	}

	public static final class Event<T> {
		private final List<T> listeners = new CopyOnWriteArrayList<>();

		Event() {
		}

		public void register(T listener) {
			listeners.add(listener);
		}

		public List<T> listeners() {
			return listeners;
		}
	}

	public static void fireLast(WorldRenderContext context) {
		String before = com.wwaypoints.legacy.LegacyDevHooks.glState();
		for (Last listener : AFTER_ENTITIES.listeners()) listener.onLast(context);
		for (Last listener : AFTER_TRANSLUCENT.listeners()) listener.onLast(context);
		for (Last listener : LAST.listeners()) listener.onLast(context);
		for (Last listener : END.listeners()) listener.onLast(context);
		com.wwaypoints.legacy.LegacyDevHooks.glCompare("world render events", before);
	}

	public static boolean fireBeforeBlockOutline(WorldRenderContext context, Object hitResult) {
		for (BeforeBlockOutline listener : BEFORE_BLOCK_OUTLINE.listeners()) {
			if (!listener.beforeBlockOutline(context, hitResult)) return false;
		}
		return true;
	}
}
