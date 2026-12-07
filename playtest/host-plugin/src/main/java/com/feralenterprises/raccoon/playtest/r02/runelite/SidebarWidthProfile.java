package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ProfileChanged;

/** Binds TPT's sidebar preferences to the active RuneLite configuration profile. */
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
		final Long profileId;
		final long boundEpoch;
		final String width;
		final String order;
		final String mode;
		synchronized (config) {
			profileId = activeProfileId();
			boundEpoch = epoch;
			width = profileId == null ? null : config.getConfiguration(GROUP, KEY);
			order = profileId == null ? null : config.getConfiguration(GROUP, RaccoonShell.SIDEBAR_ORDER_KEY);
			mode = profileId == null ? null : config.getConfiguration(GROUP, RaccoonShell.NAVIGATION_MODE_KEY);
		}
		mounted.setSidebarOrderPreferences(() -> order, value -> {
			if (!save(mounted, profileId, boundEpoch, RaccoonShell.SIDEBAR_ORDER_KEY, value))
				throw new IllegalStateException("Sidebar order could not be written to the active profile");
		});
		mounted.bindSidebarWidth(width, value -> save(mounted, profileId, boundEpoch, KEY, Integer.toString(value)));
		mounted.bindNavigationMode(mode, value -> save(mounted, profileId, boundEpoch, RaccoonShell.NAVIGATION_MODE_KEY, value.name()));
	}

	private Long activeProfileId() {
		ConfigProfile active = config.getProfile();
		return active == null ? null : active.getId();
	}

	private boolean save(RaccoonShell mounted, Long profileId, long boundEpoch, String key, String value) {
		if (shell != mounted || mounted.isDisposed() || profileId == null) return false;
		synchronized (config) {
			// RuneLite replaces the ConfigProfile instance during periodic config sync without changing its ID.
			// The epoch still fences writes after a real profile change, including a switch away and back.
			if (epoch != boundEpoch || !profileId.equals(activeProfileId())) return false;
			config.setConfiguration(GROUP, key, value);
			return true;
		}
	}
}
