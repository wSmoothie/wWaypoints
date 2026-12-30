package com.wwaypoints.legacy.fabric.api.event.player;

import com.wwaypoints.legacy.client.Player;
import com.wwaypoints.legacy.world.InteractionHand;
import com.wwaypoints.legacy.world.InteractionResult;
import com.wwaypoints.legacy.world.level.Level;
import com.wwaypoints.legacy.world.phys.BlockHitResult;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for Fabric API's use-block callback on Ornithe; the 1.8.9 right-click mixin fires it for block targets. */
@FunctionalInterface
public interface UseBlockCallback {
	Event EVENT = new Event();

	InteractionResult interact(Player player, Level world, InteractionHand hand, BlockHitResult hitResult);

	final class Event {
		private final List<UseBlockCallback> listeners = new CopyOnWriteArrayList<>();

		private Event() {
		}

		public void register(UseBlockCallback listener) {
			listeners.add(listener);
		}

		/** The first non-PASS answer, or PASS. */
		public InteractionResult fire(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
			for (UseBlockCallback listener : listeners) {
				InteractionResult result = listener.interact(player, world, hand, hitResult);
				if (result != InteractionResult.PASS) return result;
			}
			return InteractionResult.PASS;
		}
	}
}
