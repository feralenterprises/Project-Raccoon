package net.runelite.api.events;
public final class ActorDeath {
	private final net.runelite.api.Actor actor;
	public ActorDeath(net.runelite.api.Actor actor) { this.actor = actor; }
	public net.runelite.api.Actor getActor() { return actor; }
}
