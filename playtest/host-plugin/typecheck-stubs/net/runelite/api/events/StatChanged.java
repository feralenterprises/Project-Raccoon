package net.runelite.api.events;
public class StatChanged {
	private final net.runelite.api.Skill skill;
	public StatChanged(net.runelite.api.Skill skill) { this.skill = skill; }
	public net.runelite.api.Skill getSkill() { return skill; }
}
