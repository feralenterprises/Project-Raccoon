package com.feralenterprises.raccoon.playtest.r02.panel.settings;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Appearance;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.ColumnsPanel;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.event.ActionEvent;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

final class SettingsPanel extends StackPanel implements LocalBack {
	private enum Reset {
		PREFERENCES("Reset demo preferences", "Restore appearance defaults. Your demo observations will stay as they are.",
			"Reset preferences", "Restore appearance defaults. Your account observations are not affected."),
		OBSERVATIONS("Reset demo observations", "Reset the simulator observations for this review. Your appearance preferences will stay as they are.",
			null, null);
		final String label, detail, liveLabel, liveDetail;
		Reset(String label, String detail, String liveLabel, String liveDetail) {
			this.label = label; this.detail = detail; this.liveLabel = liveLabel; this.liveDetail = liveDetail;
		}
	}

	private final RouteContext context;
	private final UiContext ui;
	private final AccountScope openedScope;
	/** Normal PLAY, including when signed out: no demo or preview wording, and the demo observation reset does not exist. */
	private final boolean play;
	private final Consumer<Appearance> updateAppearance;
	private final StackPanel page = new StackPanel(5);
	private final StackPanel confirmation = new StackPanel(0);
	private final StackPanel body = new StackPanel(5);
	private final RButton interfaceTab, trackingTab, resetPreferences, resetObservations;
	private final TextBlock notice;
	private final RDropdown<Appearance.Size> size;
	private final RDropdown<String> surface;
	private final RDropdown<Appearance.Accent> accent;
	private final RDropdown<Appearance.Weight> weight;
	/** BIB-001: the account's Best in Bank optimization mode (PLAY with per-account storage only), else null. */
	private final Card interfacePage, combat, account, privacy, experimental;
	private boolean tracking;
	private Reset pending;
	private Runnable backChanged = () -> { };

	SettingsPanel(RouteContext context, Consumer<Appearance> updateAppearance) {
		super(0);
		this.context = context;
		this.updateAppearance = updateAppearance;
		ui = context.ui();
		openedScope = context.snapshot().scope();
		play = !context.preview();
		setName("r02-settings");
		add(page);
		add(confirmation);
		confirmation.setVisible(false);

		ColumnsPanel tabs = new ColumnsPanel(2, 4);
		interfaceTab = button("settings-interface", "Interface", () -> showTab(false));
		trackingTab = button("settings-tracking", "Combat & Tracking", () -> showTab(true));
		tabs.add(interfaceTab);
		tabs.add(trackingTab);
		page.add(tabs);
		page.add(body);

		interfacePage = new Card(ui, "Appearance");
		size = new RDropdown<>(ui, "Text size", List.of(Appearance.Size.values()), Appearance.Size::label,
			v -> apply(context.appearance().withSize(v)));
		accent = new RDropdown<>(ui, "Accent", List.of(Appearance.Accent.values()), SettingsPanel::label,
			v -> apply(context.appearance().withAccent(v)));
		weight = new RDropdown<>(ui, "Text weight", List.of(Appearance.Weight.values()), SettingsPanel::label,
			v -> apply(context.appearance().withWeight(v)));
		surface = new RDropdown<>(ui, "Surface", List.of("Stone", "Bronze"),
			v -> v.equals("Bronze") ? "Bronze (unavailable)" : v, this::changeSurface);
		field(interfacePage, "size", "Text size", size);
		field(interfacePage, "accent", "Accent", accent);
		field(interfacePage, "weight", "Text weight", weight);
		field(interfacePage, "surface", "Surface", surface);
		notice = note(play ? "Text size and weight apply across TPT."
			: "Text size and weight apply across this preview.");
		notice.setName("settings-appearance-status");
		interfacePage.add(notice);

		combat = new Card(ui, "Combat");
		StackPanel bestInBank = new StackPanel(3);
		CombatAdvisor advisor = context.combatAdvisor();
		// BIB-003: no account-wide objective. DPS, Balanced and Defensive are chosen per boss in the Outfitter.
		TextBlock objectives = note(play && advisor.storesSettings()
			? "Optimization objective (DPS, Balanced or Defensive) is chosen for each boss in the Outfitter and kept for this account. New bosses start on Balanced."
			: "Optimization objective: Balanced. DPS and Defensive are chosen per boss in the Outfitter while signed in to the game.");
		objectives.setName("settings-best-in-bank-objective-note");
		bestInBank.add(objectives);
		bestInBank.add(note("Assume thrall and special attacks during kill: not adjustable in this build."));
		Expandable unavailable = new Expandable(ui, "Best in Bank settings", bestInBank);
		unavailable.setName("settings-best-in-bank");
		combat.add(unavailable);
		addWilderness(context.wildernessSettings());

		account = new Card(ui, "Account & data").addAll(
			button("settings-capture", "Account Capture", () -> navigate(RouteId.CAPTURE)),
			button("settings-bank", "Bank Memory", () -> navigate(RouteId.BANK)),
			note(play ? (openedScope.live() ? "Account Capture shows which sources RuneLite has observed." : "Sign in to capture account information.")
				: "All observations are simulated. Changes stay in this review."));
		privacy = new Card(ui, "Privacy").addAll(note(play
			? "Raccoon reads no credentials; RuneLite handles your sign-in. Only this account's own observations are shown."
			: "This offline review reads no credentials and has no account connection."));
		experimental = new Card(ui, "Experimental features").addAll(
			note(play ? "Bounties uses observed account data to estimate readiness. Group sharing is deferred."
				: "Bounties is an offline preview. Group sharing is deferred."));

		resetPreferences = button("settings-reset-preferences", play ? Reset.PREFERENCES.liveLabel : Reset.PREFERENCES.label, () -> confirm(Reset.PREFERENCES));
		resetObservations = button("settings-reset-observations", Reset.OBSERVATIONS.label, () -> confirm(Reset.OBSERVATIONS));
		// Live account observations come only from the game client: there is no demo observation reset to offer.
		if (play) page.add(new Card(ui, "Reset").addAll(resetPreferences));
		else page.add(new Card(ui, "Reset").addAll(resetPreferences, resetObservations));

		getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "cancelReset");
		getActionMap().put("cancelReset", new AbstractAction() {
			@Override public void actionPerformed(ActionEvent e) { localBack(); }
		});
		context.onAppearance(this::refreshAppearance);
		refreshAppearance(context.appearance());
		showTab(false);
	}

	private static String label(Enum<?> option) {
		String name = option.name().toLowerCase(Locale.ROOT);
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	private TextBlock note(String copy) { return new TextBlock(ui, copy, FontRole.SMALL, Tone.MUTED); }
	private RButton button(String id, String label, Runnable action) {
		RButton button = new RButton(ui, label);
		button.setName(id);
		button.addActionListener(e -> action.run());
		button.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "activate");
		button.getActionMap().put("activate", new AbstractAction() {
			@Override public void actionPerformed(ActionEvent e) { button.doClick(0); }
		});
		return button;
	}

	private static final List<Integer> WILDERNESS_BUDGETS = List.of(0, 10_000, 25_000, 50_000, 100_000, 250_000, 500_000,
		1_000_000, 2_000_000, 5_000_000, 10_000_000, 25_000_000);
	private static final List<Integer> WILDERNESS_SLOTS = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);

	/**
	 * Wilderness Best in Bank (ported from Project Burrow): an explicit opt-in, the Main-mode GP limit per carried item, and
	 * how many high-value items the kit may use. Outcomes come only from this account's Items Kept on Death captures.
	 */
	private void addWilderness(com.feralenterprises.raccoon.playtest.r02.shared.WildernessSettings settings) {
		if (!play || !settings.available()) {
			combat.add(note("Wilderness Best in Bank is off. Turn it on below."));
			return;
		}
		StackPanel box = new StackPanel(3);
		RDropdown<Boolean> enabled = new RDropdown<>(ui, "Best in Bank: Wilderness bosses", List.of(false, true), v -> v ? "On" : "Off",
			settings::setEnabled);
		RDropdown<Boolean> escape = new RDropdown<>(ui, "Wilderness escape switches", List.of(false, true), v -> v ? "On" : "Off",
			settings::setEscapeSwitches);
		escape.setName("settings-wilderness-escape");
		escape.restore(settings.escapeSwitches());
		List<Integer> budgets = new java.util.ArrayList<>(WILDERNESS_BUDGETS);
		if (!budgets.contains(settings.itemBudget())) { budgets.add(settings.itemBudget()); java.util.Collections.sort(budgets); }
		RDropdown<Integer> budget = new RDropdown<>(ui, "Wilderness: GP limit per item", budgets,
			v -> v == 0 ? "0 gp (nothing of value)" : String.format(java.util.Locale.ROOT, "%,d gp", v), settings::setItemBudget);
		RDropdown<Integer> slots = new RDropdown<>(ui, "Wilderness: protected gear slots", WILDERNESS_SLOTS,
			v -> v == 3 ? "3 (unskulled death)" : v == 4 ? "4 (with Protect Item)" : Integer.toString(v), settings::setProtectedSlots);
		enabled.restore(settings.enabled());
		budget.restore(settings.itemBudget());
		slots.restore(settings.protectedSlots());
		StackPanel e = new StackPanel(1); e.add(note("Best in Bank: Wilderness bosses")); e.add(enabled); enabled.setName("settings-wilderness-enabled");
		StackPanel b = new StackPanel(1); b.add(note("GP limit per item (Main)")); b.add(budget); budget.setName("settings-wilderness-budget");
		StackPanel k = new StackPanel(1); k.add(note("Protected gear slots")); k.add(slots); slots.setName("settings-wilderness-keep");
		TextBlock status = note("Status: " + settings.status());
		status.setName("settings-wilderness-status");
		box.add(e);
		box.add(b);
		box.add(k);
		box.add(note("Wilderness escape switches"));
		box.add(escape);
		box.add(note("Scorpia only. Allow black d’hide when it improves escape defence. Each piece takes one food slot. The lockpick is separate."));
		box.add(note("Off by default. On: Wilderness bosses get Best in Bank, using standard death rules (refined by any Items Kept on Death readings). Items over the GP limit count against the protected slots; owning spares does not bypass the limit. Ironman accounts use observed spares instead of prices."));
		box.add(status);
		Runnable refresh = () -> {
			enabled.restore(settings.enabled());
			escape.restore(settings.escapeSwitches());
			if (budget.selected() == null || budget.selected() != settings.itemBudget()) budget.restore(settings.itemBudget());
			slots.restore(settings.protectedSlots());
			status.setText("Status: " + settings.status());
			revalidate();
			repaint();
		};
		settings.addListener(refresh);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !isDisplayable())
				settings.removeListener(refresh);
		});
		Expandable wilderness = new Expandable(ui, "Wilderness Best in Bank", box);
		wilderness.setName("settings-wilderness");
		combat.add(wilderness);
	}

	private void field(Card card, String id, String name, JComponent component) {
		StackPanel field = new StackPanel(1);
		component.setName("settings-" + id);
		field.add(note(name));
		field.add(component);
		card.add(field);
	}

	private void showTab(boolean showTracking) {
		if (tracking == showTracking && body.getComponentCount() > 0) return;
		tracking = showTracking;
		interfaceTab.setSelected(!tracking);
		trackingTab.setSelected(tracking);
		body.removeAll();
		if (tracking) {
			body.add(combat);
			body.add(account);
			body.add(privacy);
			body.add(experimental);
		} else {
			body.add(interfacePage);
		}
		revalidate();
		repaint();
	}

	private void refreshAppearance(Appearance value) {
		size.restore(value.size());
		accent.restore(value.accent());
		weight.restore(value.weight());
		String current = label(value.surface());
		surface.setOptions(value.surface() == Appearance.Surface.STONE ? List.of("Stone", "Bronze")
			: List.of("Stone", "Bronze", current));
		surface.restore(current);
	}

	private void changeSurface(String value) {
		if (value.equals("Stone")) {
			apply(context.appearance().withSurface(Appearance.Surface.STONE));
		} else if (value.equals("Bronze")) {
			surface.restore(label(context.appearance().surface()));
			notice.setText("The Bronze surface is unavailable in this " + (play ? "build." : "preview."));
		}
	}

	private boolean currentScope() { return openedScope.equals(context.snapshot().scope()); }
	private void apply(Appearance value) { if (currentScope()) updateAppearance.accept(value); }
	private void navigate(RouteId route) { if (currentScope()) context.navigate(route); }

	private void confirm(Reset reset) {
		if (!currentScope() || pending != null || (play && reset == Reset.OBSERVATIONS)) return;
		pending = reset;
		RButton cancel = button("settings-cancel", "Cancel", this::localBack);
		RButton submit = button("settings-confirm", "Reset", this::applyReset);
		ColumnsPanel actions = new ColumnsPanel(2, 4);
		actions.add(cancel);
		actions.add(submit);
		confirmation.add(new Card(ui, play ? "Reset preferences?" : "Reset demo?").addAll(note(play ? reset.liveDetail : reset.detail), actions));
		page.setVisible(false);
		confirmation.setVisible(true);
		backChanged.run();
		revalidate();
		repaint();
		SwingUtilities.invokeLater(cancel::requestFocusInWindow);
	}

	private void applyReset() {
		Reset reset = pending;
		if (reset == null || !currentScope()) return;
		localBack();
		if (reset == Reset.PREFERENCES) {
			apply(Appearance.DEFAULTS);
			notice.setText(play ? "Preferences restored." : "Demo preferences restored.");
			showTab(false);
		} else if (!play) {
			context.dispatch(FixtureAction.of(FixtureAction.Kind.RESET_OBSERVATIONS));
		}
	}

	@Override public boolean hasLocalBack() { return pending != null; }
	@Override public void localBack() {
		Reset closing = pending;
		if (closing == null) return;
		pending = null;
		confirmation.removeAll();
		confirmation.setVisible(false);
		page.setVisible(true);
		backChanged.run();
		revalidate();
		repaint();
		SwingUtilities.invokeLater((closing == Reset.PREFERENCES ? resetPreferences : resetObservations)::requestFocusInWindow);
	}

	@Override public void setLocalBackListener(Runnable listener) { backChanged = listener; }
}
