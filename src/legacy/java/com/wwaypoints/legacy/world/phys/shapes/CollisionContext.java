package com.wwaypoints.legacy.world.phys.shapes;

/** 1.8.9 stand-in for Mojang's {@code CollisionContext}; 1.8.9 shapes don't depend on who asks. */
public final class CollisionContext {
	private static final CollisionContext EMPTY = new CollisionContext();

	private CollisionContext() {
	}

	public static CollisionContext of(Object entity) {
		return EMPTY;
	}

	public static CollisionContext empty() {
		return EMPTY;
	}
}
