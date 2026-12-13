package net.runelite.api.events;
public class HitsplatApplied {
	private net.runelite.api.Actor actor;
	private net.runelite.api.Hitsplat hitsplat;
	public net.runelite.api.Actor getActor() { return actor; }
	public void setActor(net.runelite.api.Actor actor) { this.actor = actor; }
	public net.runelite.api.Hitsplat getHitsplat() { return hitsplat; }
	public void setHitsplat(net.runelite.api.Hitsplat hitsplat) { this.hitsplat = hitsplat; }
}
