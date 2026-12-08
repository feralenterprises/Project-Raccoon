package com.feralenterprises.raccoon.playtest.r02.host;

/**
 * Account-scope guard input. Simulated data may be shown only while no game account can be signed in. The host maps
 * the client's {@code GameState} by name (so this class has no RuneLite dependency): the start-up and login-screen
 * states are OPEN. Only LOGGED_IN permits live observations, and transitional or unknown states withhold them.
 */
public enum ClientPhase {
	/** No account session exists: fixtures may be shown. */
	OPEN,
	/** Account identity or client state is pending. */
	SUSPENDED,
	/** The client can provide an authenticated account observation. */
	AUTHENTICATED,
	/** World change or interruption: wait for a new live observation. */
	TRANSITION;

	public static ClientPhase ofGameState(String gameStateName) {
		if (gameStateName == null) return SUSPENDED;
		switch (gameStateName) {
			case "STARTING":
			case "LOGIN_SCREEN":
			case "LOGIN_SCREEN_AUTHENTICATOR":
				return OPEN;
			case "LOGGED_IN":
				return AUTHENTICATED;
			case "LOADING":
			case "HOPPING":
			case "CONNECTION_LOST":
				return TRANSITION;
			default:
				return SUSPENDED;
		}
	}
}
