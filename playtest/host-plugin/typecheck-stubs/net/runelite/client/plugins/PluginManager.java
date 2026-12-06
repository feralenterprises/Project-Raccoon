package net.runelite.client.plugins;
public class PluginManager {
	public void setPluginEnabled(Plugin plugin, boolean enabled) { }
	public boolean stopPlugin(Plugin plugin) throws PluginInstantiationException { return true; }
	public boolean isPluginEnabled(Plugin plugin) { return false; }
	public java.util.Collection<Plugin> getPlugins() { return java.util.Collections.emptyList(); }
}
