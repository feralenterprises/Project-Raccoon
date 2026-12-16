package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenDataset;
import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.LiveDispatch;
import com.feralenterprises.raccoon.playtest.r02.host.HostAssets;
import com.feralenterprises.raccoon.playtest.r02.host.LiveFrame;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.StaticLaneRegistration;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.BankInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.LaneInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.runelite.RuneLiteFonts;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.component.StateNotice;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.function.Function;
import net.runelite.client.util.Filepath;

/** Owns one installed sidebar session. The live fence is shared with the isolated host. */
final class BundledSidebar implements LiveDispatch.Target, AutoCloseable {
	static final class Catalogs {
		final FixtureDispatcher dispatcher;
		final List<RouteRegistration> routes;
		final Map<String, BufferedImage> art;

		Catalogs(FixtureDispatcher dispatcher, List<RouteRegistration> routes, Map<String, BufferedImage> art) {
			this.dispatcher = dispatcher;
			this.routes = routes;
			this.art = art;
		}

		static Catalogs load() throws IOException {
			CombatCatalog combat = CombatCatalog.bundled();
			List<EncounterDef> encounters = combat.encounters().stream().map(row -> new EncounterDef(
				row.key, row.name, row.category, row.rank == 0 ? null : row.difficulty,
				row.key.equals("dagannoth-kings") ? FrozenDataset.DAGANNOTH_KC_KEYS : List.of(row.key)))
				.collect(Collectors.toUnmodifiableList());
			Registry registry = new Registry(BankInputs.load(LaneInputs.bundled()).itemDefinitions(), encounters);
			FixtureDispatcher dispatcher = new FixtureDispatcher(registry, new FixtureClock(Instant.now()));
			Map<String, BufferedImage> art = BundledImages.load();
			return new Catalogs(dispatcher, StaticLaneRegistration.bundled(dispatcher, combat, art.get("PR-003")), art);
		}
	}

	final LiveDispatch dispatch = new LiveDispatch(this, LiveDispatch.swing());
	private R02Composition composition;
	private LiveFrame frame;
	private AccountStore store;
	private NormalServices services;
	private ClientPhase phase = ClientPhase.SUSPENDED;
	private LiveObservation pending;
	private int epoch;
	private boolean closed;
	private com.feralenterprises.raccoon.ui.r02.R02Look look;

	/** The mounted shell, or null before mount and after close. EDT only. */
	com.feralenterprises.raccoon.ui.shell.RaccoonShell shell() { return closed || composition == null ? null : composition.shell(); }

	void mount(Catalogs catalogs, Filepath accountDirectory, AssetProvider assets, RaccoonPanel panel) {
		mount(catalogs, accountDirectory, assets, panel, null, key -> null, null);
	}

	void mount(Catalogs catalogs, Filepath accountDirectory, AssetProvider assets, RaccoonPanel panel, NormalServices services, Function<String, BufferedImage> skillSprites) {
		mount(catalogs, accountDirectory, assets, panel, services, skillSprites, null);
	}

	/** {@code look}: the approved R02 look over the cleared release art, or null for the prototype painting. */
	void mount(Catalogs catalogs, Filepath accountDirectory, AssetProvider assets, RaccoonPanel panel, NormalServices services, Function<String, BufferedImage> skillSprites, com.feralenterprises.raccoon.ui.r02.R02Look look) {
		if (closed) return;
		this.services = services;
		R02Assets panelAssets = new R02Assets() {
			@Override public BufferedImage art(String id) {
				BufferedImage image = catalogs.art.get(id);
				return image != null ? image : lookArt(look, id);
			}
			@Override public BufferedImage item(int id) { return assets.itemIcon(id, 1, panel::repaint); }
            @Override public void resolveItemName(int id, java.util.function.Consumer<String> ready) {
                if (services != null) services.resolveItemName(id, ready);
            }
			@Override public BufferedImage skillIcon(String skill) { return skillSprites.apply(skill); }
			@Override public BufferedImage portrait(String encounter) { return portraitArt(look, encounter); }
		};
		UiContext ui = new UiContext(look == null ? new RuneLiteFonts() : new com.feralenterprises.raccoon.ui.r02.type.R02FontSource(look.skin.type),
			new HostAssets(panelAssets, assets));
		if (look != null) ui.setLook(look);
		this.look = look;
		catalogs.dispatcher.restrictToLiveAccounts(dispatch::acceptsAccount);
		composition = new R02Composition(ui, catalogs.dispatcher, panelAssets, catalogs.routes, true);
		AccountFiles files = new AccountFiles(accountDirectory);
		store = new AccountStore(files, (event, detail) -> { });
		frame = new LiveFrame(catalogs.dispatcher, () -> ++epoch, (event, detail) -> { }, store);
		frame.setAccountCheck(dispatch::acceptsAccount);
		if (services != null) services.mount(composition, frame, store, files, accountDirectory);
		panel.showContent(composition.shell());
		LiveObservation waiting = pending;
		accountUnavailable();
		if (waiting != null) live(waiting);
	}

	/** Kit signature art (SIG-01...) by its id, from the bundled R02 art pack index. */
	static BufferedImage lookArt(com.feralenterprises.raccoon.ui.r02.R02Look look, String id) {
		if (look == null || id == null) return null;
		BufferedImage image = look.skin.image(id);
		if (image != null) return image;
		for (String name : look.skin.art.index().entries().keySet())
			if (name.startsWith(id + "_")) return look.skin.image(name);
		return null;
	}

	/** Encounter and activity portraits from the bundled R02 art pack, by the pack's portrait names. */
	static BufferedImage portraitArt(com.feralenterprises.raccoon.ui.r02.R02Look look, String key) {
		if (look == null || key == null) return null;
		BufferedImage image = look.skin.image("portrait-" + key);
		if (image == null) image = look.skin.image("bounty-" + key);
		if (image == null) image = look.skin.image(key);
		return image != null ? image : bossIcon(look, key);
	}

	/** RuneLite's own boss hiscore icon (game cache sprite) for an encounter the art pack has no portrait for. */
	private static BufferedImage bossIcon(com.feralenterprises.raccoon.ui.r02.R02Look look, String key) {
		Integer sprite = BOSS_ICONS.get(key);
		return sprite == null ? null : look.skin.image("sprite-" + sprite + "_0-boss-icon");
	}

	private static final Map<String, Integer> BOSS_ICONS = bossIcons();

	private static Map<String, Integer> bossIcons() {
		Map<String, Integer> icons = new java.util.HashMap<>();
		for (net.runelite.client.hiscore.HiscoreSkill skill : net.runelite.client.hiscore.HiscoreSkill.values()) {
			if (skill.getType() != net.runelite.client.hiscore.HiscoreSkillType.BOSS || skill.getSpriteId() <= 0) continue;
			String key = skill.getName().toLowerCase(java.util.Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
			icons.putIfAbsent(key, skill.getSpriteId());
		}
		return java.util.Collections.unmodifiableMap(icons);
	}

	@Override public void phase(ClientPhase newPhase) {
		if (!closed && phase != newPhase) {
			phase = newPhase;
			accountUnavailable();
		}
	}

	@Override public void accountUnavailable() {
		pending = null;
		if (frame == null || closed) return;
		frame.reset();
		StateNotice.Presence notice = phase == ClientPhase.OPEN ? StateNotice.Presence.SIGNED_OUT
			: phase == ClientPhase.TRANSITION ? StateNotice.Presence.RECONNECTING : StateNotice.Presence.WAITING;
		composition.accountUnavailable(notice, ++epoch);
		composition.shell().setFootnote(phase == ClientPhase.OPEN ? "Signed out" : "Waiting for account data", false);
	}

	@Override public void live(LiveObservation observation) {
		if (closed || phase != ClientPhase.AUTHENTICATED || !dispatch.acceptsAccount(observation.accountKey())) return;
		if (frame == null) {
			pending = observation;
			return;
		}
		if (frame.publish(observation)) {
			String displayName = observation.displayName();
			composition.shell().setFootnote((displayName == null ? "Your account" : displayName) + " · Live", true);
		}
	}

	@Override public void close() {
		if (closed) return;
		closed = true;
		pending = null;
		try {
			if (frame != null) frame.end();
		} finally {
			try {
				if (composition != null) {
					try { composition.dispose(); }
					finally { composition.fixtures().retire(); }
				}
			} finally {
				try { if (services != null) services.close(); }
				finally {
					try { if (store != null) store.close(); }
					finally { if (look != null) look.skin.clock.dispose(); }
				}
			}
		}
	}
}
