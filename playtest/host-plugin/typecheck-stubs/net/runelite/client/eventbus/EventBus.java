package net.runelite.client.eventbus;
public class EventBus {
	public final java.util.List<Object> registered = new java.util.ArrayList<>();
	public synchronized void register(final Object object) { registered.add(object); }
	public synchronized void unregister(final Object object) { registered.remove(object); }
}
