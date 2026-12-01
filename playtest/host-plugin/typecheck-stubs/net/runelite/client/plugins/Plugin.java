package net.runelite.client.plugins;
public abstract class Plugin {
	protected com.google.inject.Injector injector;
	protected void startUp() throws Exception { }
	protected void shutDown() throws Exception { }
	public final com.google.inject.Injector getInjector() { return injector; }
}
