package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ProfileChanged;

/** Owns only TPT's total sidebar width in the active RuneLite configuration profile. */
final class SidebarWidthProfile {
	private static final String GROUP = "raccoon-r02-appearance";
	private static final String KEY = "sidebarTotalWidth";

	private final ConfigManager config;
	private final EventBus events;
	// Shell and registration are EDT-owned. Epoch is guarded by config, like profile replacement.
	private RaccoonShell shell;
	private long epoch;

	SidebarWidthProfile(ConfigManager config, EventBus events) {
		this.config = config;
		this.events = events;
	}

	void start() {
		events.register(this);
	}

	void mount(RaccoonShell mounted) {
		shell = mounted;
		bind();
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event) {
		synchronized (config) {
			++epoch;
		}
		SwingUtilities.invokeLater(this::bind);
	}

	void stop() {
		events.unregister(this);
		shell = null;
	}

	private void bind() {
		RaccoonShell mounted = shell;
		if (mounted == null || mounted.isDisposed()) return;
		final ConfigProfile profile;
		final long boundEpoch;
		final String stored;
		final String orderKey = RaccoonShell.SIDEBAR_ORDER_KEY;
		synchronized (config) {
			profile = config.getProfile();
			boundEpoch = epoch;
			stored = profile == null ? null : config.getConfiguration(GROUP, KEY);
		}
		mounted.setSidebarOrderPreferences(() -> {
			synchronized (config) {
				return profile != null && epoch == boundEpoch && config.getProfile() == profile
					? config.getConfiguration(GROUP, orderKey) : null;
			}
		}, order -> {
			synchronized (config) {
				if (shell != mounted || mounted.isDisposed() || profile == null || epoch != boundEpoch || config.getProfile() != profile)
					throw new IllegalStateException("Sidebar configuration profile changed");
				config.setConfiguration(GROUP, orderKey, order);
			}
		});
		mounted.bindSidebarWidth(stored, width -> {
			if (shell != mounted || mounted.isDisposed() || profile == null) return false;
			// ProfileChanged can still be queued, and the active profile can have switched away and back.
			synchronized (config) {
				if (epoch != boundEpoch || config.getProfile() != profile) return false;
				config.setConfiguration(GROUP, KEY, Integer.toString(width));
				return true;
			}
		});
	}
}
