package com.feralenterprises.raccoon.production;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Starts RuneLite with Trash Panda Tracker loaded, the same way RuneLite's example plugin is tested. */
public class TptHubTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(RaccoonPlugin.class);
		RuneLite.main(args);
	}
}
