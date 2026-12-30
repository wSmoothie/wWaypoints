package com.wwaypoints.legacy.world;

/** 1.8.9 stand-in for Mojang's {@code InteractionResult}. */
public enum InteractionResult {
	SUCCESS,
	CONSUME,
	PASS,
	FAIL;

	public boolean consumesAction() {
		return this == SUCCESS || this == CONSUME;
	}
}
