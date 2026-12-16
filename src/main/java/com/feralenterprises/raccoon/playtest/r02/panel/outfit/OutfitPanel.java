package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import com.feralenterprises.raccoon.playtest.r02.shared.SwapHighlight;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Encounter;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Kit;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Slot;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.ItemSlots;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.layout.ColumnsPanel;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.env.Environment;
import com.feralenterprises.raccoon.ui.r02.env.HeaderHero;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.shell.RouteAware;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import static com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.*;

final class OutfitPanel extends StackPanel implements LocalBack, RouteAware, Disposable {
	private static final List<String> STYLES = List.of("melee", "ranged", "magic");
	private static final String[] SLOTS = {"Head", "Cape", "Neck", "Ammo", "Weapon", "Body", "Shield", "Legs", "Gloves", "Boots", "Ring"};
	private static final int[][] DOLL = {{1,0},{0,1},{1,1},{2,1},{0,2},{1,2},{2,2},{1,3},{0,4},{1,4},{2,4}};

	enum Source {
		WIKI("Wiki Recommended"), BANK("Best in Bank"), CUSTOM("Custom");
		final String label;
		Source(String label) { this.label = label; }
	}

	private final RouteContext context;
	private final CombatCatalog catalog;
	private final UiContext ui;
	private final StackPanel hero = new StackPanel(0);
	/** The approved animated header, created once while the R02 look is attached (see {@link #renderHero}). */
	private HeaderHero heroView;
	private final StackPanel body = new StackPanel(5);
	private final StackPanel detail = new StackPanel(0);
	private final List<Encounter> options;
	private final RDropdown<Encounter> picker;
	private final SearchField search;
	private final JComponent noMatches;
	private final Map<String, List<String>> styles = new HashMap<>();
	private final Set<String> copiedKits = new HashSet<>();
	private Encounter selected;
	private boolean riskOpen = true, planDetailsOpen;
	private TextBlock bankTitle;
	private boolean showingUpdatingPlan;
	private Source source = Source.BANK;
	private boolean wikiEnabled;
	private volatile long setupEpoch;
	private javax.swing.JDialog setupDialog;
	private boolean showDifferences, notesOpen = true, dropsOpen;
	private JComponent slotOpener;
	private Point slotScroll;
	private Runnable onBackChanged = () -> { };
	/** Solis review of #17: the plan is held only with its boss/style and evidence; used only while both are current. */
	private final BankPlanFence bankPlan = new BankPlanFence();
	private final SwapHighlight swapHighlight;
	private long swapEpoch;
	private long swapControls;
	private String highlightPlanKey;
	private boolean swapsOpen, disposed;
	/** The outstanding request (boss/style and evidence), so an unchanged body never asks again. */
	private BankPlanFence.Request pendingPlan;
	/** The current snapshot's evidence key, computed once per snapshot. */
	private FixtureSnapshot evidenceOf;
	private List<Object> evidence;
	private FixtureSnapshot planningScope;
	/** PLAY: the live account's saved setups (null until read), the chosen setup per encounter and style, the last store message. */
	private CombatAdvisor.Loadouts saved;
	private boolean savedRequested;
	private final Map<String, String> chosenSetup = new HashMap<>();
	private String setupMessage = "";

	OutfitPanel(RouteContext context, CombatCatalog catalog) {
		super(5);
		this.context = context;
		this.catalog = catalog;
		swapHighlight = context.swapHighlight();
		swapEpoch = swapHighlight == null ? 0 : swapHighlight.epoch();
		ui = context.ui();
		wikiEnabled = context.outfitPreferences().wikiEnabled(context.snapshot().scope());
		selected = initialEncounter();
		setName("outfitter");
		add(hero);
		options = new ArrayList<>(catalog.encounters());
		options.add(CombatCatalog.WILDERNESS_SLAYER);
		Card encounter = card("Encounter");
		search = new SearchField(ui, "Find an encounter…", this::filter);
		search.setName("outfit-search");
		search.getAccessibleContext().setAccessibleName("Find a boss or activity");
		picker = new RDropdown<>(ui, "Encounter", options,
			e -> e == CombatCatalog.WILDERNESS_SLAYER ? "Wilderness Slayer (activity)" : name(e), this::select);
		picker.setName("outfit-encounter");
		picker.restore(selected);
		search.addActionListener(event -> {
			if (picker.getItemCount() == 0) return;
			Encounter first = picker.getItemAt(0);
			select(first == selected && picker.getItemCount() > 1 ? picker.getItemAt(1) : first);
		});
		noMatches = note(ui, "No matching bosses or activities.");
		noMatches.setVisible(false);
		add(encounter.addAll(search, picker, noMatches));
		add(detail);
		detail.setVisible(false);
		add(body);
		getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "closeSlot");
		getActionMap().put("closeSlot", new AbstractAction() {
			@Override public void actionPerformed(java.awt.event.ActionEvent e) { if (hasLocalBack()) localBack(); }
		});
		context.onSnapshot(s -> {
			boolean refreshed = trackPlanningScope(s);
			if (swapHighlight != null) swapHighlight.validate(this, CombatEvidence.swapAuthority(evidence(s)));
			if (saved != null && !saved.account.equals(s.scope().account()) || savedRequested && !s.scope().live()) {
				saved = null; savedRequested = false; setupMessage = ""; chosenSetup.clear();
				if (source == Source.CUSTOM) refreshBody();
			}
			// A relevant change (another account, a bank, carried-item or level change; not an XP drop) retires the plan
			// and any outstanding request; Best in Bank and Custom (which saves from it) replan from the new evidence.
			boolean dropped = bankPlan.invalidate(evidence(s));
			if (dropped || pendingPlan != null && !pendingPlan.matches(bankKey(), evidence(s))) retirePlanRequest();
			if (source != Source.BANK && source != Source.CUSTOM) return;
			offerBankPreparation(); // publish the current preparation or its status in one update
			if (refreshed || dropped || showingUpdatingPlan && updatingBankPlan() == null) {
				// Game-driven updates must leave keyboard focus with the player.
				refreshBody();
			} else {
				if (bankTitle != null) bankTitle.setText(bankStatus());
				requestBankPlan(s);
			}
		});
		renderHero();
		refreshBody();
	}

	/** Same encounter registry as Bandit's Bounties. Pick once, not on every refresh. */
	private Encounter initialEncounter() {
		// Keep the pinned archived reference for offline review, not PLAY.
		if (context.preview()) return catalog.encounter("vorkath");
		List<Encounter> all = catalog.encounters();
		List<String> known = all.stream().map(e -> e.key).collect(Collectors.toList());
		List<String> candidates = all.stream()
			.filter(e -> !WildernessSafety.boss(context.snapshot(), e.key, e.category).wilderness())
			.filter(e -> STYLES.stream().anyMatch(style -> context.combatAdvisor().supports(name(e), style)))
			.map(e -> e.key).collect(Collectors.toList());
		if (candidates.isEmpty()) candidates = all.stream()
			.filter(e -> !WildernessSafety.boss(context.snapshot(), e.key, e.category).wilderness())
			.map(e -> e.key).collect(Collectors.toList());
		String key = context.outfitPreferences().restoreOrChoose(context.snapshot().scope(), known, candidates,
			bound -> java.util.concurrent.ThreadLocalRandom.current().nextInt(bound));
		return catalog.encounter(key);
	}

	private void rememberBoss() {
		if (!activity()) context.outfitPreferences().remember(context.snapshot().scope(), selected.key);
	}

	private String name(Encounter e) {
		return context.registry().encounter(e.key).map(d -> d.name()).orElse(e.name);
	}

	private Card card(String title) {
		return card(title, false);
	}

	private Card card(String title, boolean scene) {
		return card(title, scene, null);
	}

	private Card card(String title, boolean scene, JLabel badge) {
		return new Card(ui, title) {
			private final JComponent headingBand = mountHeading();

			private JComponent mountHeading() {
				JComponent heading = headingComponent();
				if (badge == null) return heading;
				JPanel row = new JPanel(new BorderLayout(6, 0));
				row.setOpaque(false);
				row.add(heading, BorderLayout.CENTER);
				row.add(badge, BorderLayout.LINE_END);
				add(row, 0);
				return row;
			}

			@Override protected void paintComponent(Graphics g) {
				if (!OutfitPanel.this.ui.themed()) {
					super.paintComponent(g);
					return;
				}
				Environment env = environment();
				if (env != null) {
					OutfitTheme.paintCard(g, this, env, look().skin, scene, headingBand,
						catalog.art(selected.environment, scene), catalog.art(selected.environment, false));
					return;
				}
				Graphics2D copy = Paints.prepare(g);
				BufferedImage texture = catalog.art(selected.environment, scene);
				if (texture != null) cover(copy, texture, getWidth(), getHeight());
				copy.setColor(Paints.alpha(outfitSurface(selected.environment), texture == null ? 222 : scene ? 147 : 192));
				copy.fillRect(2, 2, getWidth() - 4, getHeight() - 4);
				copy.dispose();
			}

			@Override protected void paintChildren(Graphics g) {
				super.paintChildren(g);
				Environment env = OutfitPanel.this.ui.themed() ? environment() : null;
				if (env != null) OutfitTheme.paintCardEdge(g, this, env);
			}

			@Override protected java.awt.Color headingColor() {
				Environment env = OutfitPanel.this.ui.themed() ? environment() : null;
				return env == null ? null : env.light;
			}
		};
	}

	private R02Look look() { return R02Look.of(ui); }

	/**
	 * The approved environment for the selected encounter ({@code tokens/environments.json} outfitter_by_boss): colour
	 * tokens, scenery, ambient effect and portrait. Null without the approved look, or for an encounter it does not
	 * list (Wilderness Slayer), which keeps the previous painting.
	 */
	private Environment environment() {
		R02Look look = look();
		if (look == null || selected == null || activity()) return null;
		return look.skin.environments.encounter(selected.key).orElse(null);
	}

	/** Wilderness switch or capture status changed: redraw if a Wilderness encounter is showing. */
	private final Runnable wildernessChanged = () -> SwingUtilities.invokeLater(() -> {
		if (!disposed && selected != null && risk().wilderness()) refreshBody();
	});

	/** Stops the header's ambient animation and art listener when the shell disposes this cached page. */
	@Override
	public void dispose() {
		disposed = true;
		setupEpoch++;
		if (setupDialog != null) setupDialog.dispose();
		context.wildernessSettings().removeListener(wildernessChanged);
		clearSwap();
		retirePlanRequest();
		if (heroView != null) { heroView.dispose(); heroView = null; }
	}

	private void filter(String query) {
		List<Encounter> matches = options.stream().filter(e -> e.matches(query)).collect(Collectors.toList());
		noMatches.setVisible(matches.isEmpty());
		// Owner live audit 2026-12-12: typing "zulrah" showed Zulrah in the picker while the page still planned Vorkath.
		// The picker always shows the encounter actually selected; matches follow it until one is chosen (Enter or click).
		List<Encounter> shown = new ArrayList<>(matches.size() + 1);
		if (!matches.contains(selected)) shown.add(selected);
		shown.addAll(matches);
		picker.setOptions(shown);
		picker.restore(selected);
		revalidate();
	}

	private void select(Encounter encounter) {
		if (selected != encounter) {
			setupEpoch++;
			clearSwap();
			riskOpen = false;
			planDetailsOpen = false;
			retirePlanRequest();
		}
		selected = encounter;
		rememberBoss();
		if (activity()) source = Source.BANK;
		search.setText("");
		filter("");
		showDifferences = false;
		renderHero();
		refreshBody();
		onBackChanged.run();
		restore(this, picker, new Point());
	}

	private boolean activity() { return selected == CombatCatalog.WILDERNESS_SLAYER; }

	private WildernessSafety.Result risk() {
		return activity() ? WildernessSafety.activity(context.snapshot(), selected.key)
			: WildernessSafety.boss(context.snapshot(), selected.key, selected.category);
	}

	private boolean bankPermitted() {
		return !activity() && risk().ownedPlanning == WildernessSafety.OwnedPlanning.STANDARD_RULES;
	}

	/**
	 * Publishes the selected encounter's environment to the shell, which repaints the Outfitter panel backdrop from it
	 * (side shading, tint wash and surface: the approved {@code #route} template) instead of the recorded default.
	 */
	private void publishEnvironment() {
		Environment env = ui.themed() ? environment() : null;
		com.feralenterprises.raccoon.ui.shell.PageHost host = (com.feralenterprises.raccoon.ui.shell.PageHost)
			SwingUtilities.getAncestorOfClass(com.feralenterprises.raccoon.ui.shell.PageHost.class, this);
		JComponent page = host == null ? this : host.content();
		if (page.getClientProperty(com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops.ENVIRONMENT_PROPERTY) == env) return;
		page.putClientProperty(com.feralenterprises.raccoon.ui.r02.env.RouteBackdrops.ENVIRONMENT_PROPERTY, env);
		java.awt.Component shell = SwingUtilities.getAncestorOfClass(com.feralenterprises.raccoon.ui.shell.RaccoonShell.class, this);
		if (shell != null) shell.repaint();
	}

	@Override
	public void addNotify() {
		super.addNotify();
		context.wildernessSettings().removeListener(wildernessChanged);
		if (!disposed) context.wildernessSettings().addListener(wildernessChanged);
		publishEnvironment();
	}

	private void renderHero() {
		hero.removeAll();
		publishEnvironment();
		Environment env = ui.themed() ? environment() : null;
		if (env != null) {
			// The approved boss header: environment scenery, breathing glow, idle portrait and ambient particles.
			if (heroView == null) heroView = new HeaderHero(look().skin);
			heroView.setName("outfit-hero");
			heroView.showEncounter(env, name(selected), selected.area);
			heroView.setPortraitPlaceholder(null);
			hero.add(heroView);
			hero.revalidate();
			hero.repaint();
			return;
		}
		StackPanel heading = new StackPanel(2);
		heading.add(title(ui, name(selected)));
		if (!selected.area.isEmpty()) heading.add(note(ui, selected.area));
		BufferedImage image = activity() ? context.assets().skillIcon("ranged") : context.assets().portrait(selected.key);
		hero.add(card(null, true).addAll(new PictureRow(picture(ui, image, name(selected), 74, 66), heading, 74, 66, 7)));
		hero.revalidate();
		hero.repaint();
	}

	// Some encounters have a documented approach but no archived Wiki kit. Do not guess between styles.
	static String defaultStyle(Encounter encounter, boolean bank, java.util.function.Predicate<String> supported) {
		if (bank && encounter.defaultStyle.isEmpty() && encounter.approaches.size() == 1) {
			String approach = encounter.approaches.get(0);
			if (STYLES.contains(approach) && supported.test(approach)) return approach;
		}
		return encounter.defaultStyle;
	}

	private List<String> selectedStyles() {
		List<String> savedStyles = styles.get(selected.key);
		List<String> chosen = savedStyles != null ? savedStyles : List.of(defaultStyle(selected, source == Source.BANK,
			style -> context.combatAdvisor().supports(name(selected), style)));
		if (chosen.size() > 1 && switchStyleCombinations().stream().noneMatch(combo -> combo.containsAll(chosen)))
			return List.of(chosen.get(0));
		return chosen;
	}

	private String style() {
		List<String> chosen = selectedStyles();
		return source == Source.WIKI && chosen.size() > 1 ? selected.switchPrimary : chosen.get(0);
	}

	private List<List<String>> switchStyleCombinations() {
		if (source == Source.BANK) return bankPermitted() ? context.combatAdvisor().switchStyleCombinations(name(selected)) : List.of();
		if (source != Source.WIKI || "compare-only".equals(selected.switchMode)
				|| !selected.kits.containsKey(selected.switchPrimary)) return List.of();
		List<String> combined = new ArrayList<>();
		combined.add(selected.switchPrimary);
		for (String target : selected.switchTargets) {
			if (selected.kits.containsKey(target) && !combined.contains(target)) combined.add(target);
		}
		return combined.size() > 1 ? List.of(List.copyOf(combined)) : List.of();
	}

	private boolean bankSupportsSelectedStyles() {
		List<String> chosen = selectedStyles();
		return chosen.size() == 1 ? context.combatAdvisor().supports(name(selected), chosen.get(0))
			: switchStyleCombinations().stream().anyMatch(combo -> combo.size() == chosen.size() && combo.containsAll(chosen));
	}

	private String styleLabel() {
		return styleLabel(selectedStyles());
	}

	/**
	 * OUT-STYLE-02: several documented approaches and no archived style is a choice for the player (Outfitter never
	 * guesses between them), not an unknown style.
	 */
	static String styleLabel(List<String> styles) {
		if (styles.isEmpty() || styles.stream().allMatch(String::isEmpty)) return "Choose a style";
		return styles.stream().map(CombatCatalog::styleName).collect(Collectors.joining(" + "));
	}
	private String kitKey() { return selected.key + "|" + style(); }

	private Kit shownKit() {
		if (source == Source.BANK) return bankKit();
		if (source == Source.CUSTOM && storesSetups()) {
			CombatAdvisor.Loadout l = chosenSetup();
			return l == null ? null : Kit.ofSlots(slots(l.gear, 11), slots(l.inventory, 28));
		}
		if (wikiEnabled && (source == Source.WIKI || source == Source.CUSTOM && copiedKits.contains(kitKey()))) return selected.kits.get(style());
		return null;
	}

	/**
	 * Owner live audit 2026-12-12: a style chosen under Best in Bank (Vorkath magic) has no archived Wiki kit, so the Wiki
	 * view said "No verified loadout fixture" while Boss Chronicle listed the archived Ranged loadout. The Wiki view shows
	 * an archived kit's style: the encounter's default when archived, otherwise its first archived style.
	 */
	static String wikiStyle(String chosen, String defaultStyle, java.util.Set<String> archived) {
		if (archived.isEmpty() || archived.contains(chosen)) return chosen;
		return archived.contains(defaultStyle) ? defaultStyle : archived.iterator().next();
	}

	static List<Source> sourcesFor(boolean wiki, boolean activity, boolean custom) {
		List<Source> choices = new ArrayList<>();
		choices.add(Source.BANK);
		if (custom && !activity) choices.add(Source.CUSTOM);
		if (wiki) choices.add(Source.WIKI);
		return choices;
	}

	private void refreshBody() {
		if (source == Source.WIKI) {
			String shown = style(), archived = wikiStyle(shown, selected.defaultStyle, selected.kits.keySet());
			if (!archived.equals(shown)) styles.put(selected.key, List.of(archived));
		}
		long controls = ++swapControls;
		if (highlightPlanKey != null && !highlightPlanKey.equals(bankKey())) clearSwap();
		if (slotOpener != null) closeSlot(false);
		body.removeAll();
		bankTitle = null;
		WildernessSafety.Result risk = risk();
		if (risk.wilderness()) body.add(WildernessWarnings.card(ui, risk, riskOpen, open -> riskOpen = open, context.wildernessSettings()));
		Kit example = wikiEnabled ? selected.kits.get(style()) : null;
		Kit kit = shownKit();
		Card prep = card("Prepare your kit");
		RDropdown<Source> sources = new RDropdown<>(ui, "Gear source", sourcesFor(wikiEnabled, activity(), storesSetups()),
			s -> s == Source.BANK && !bankPermitted() ? (risk.wilderness() && context.wildernessSettings().enabled() ? "Best in Bank (setting up)" : "Best in Bank (off)") : s.label, s -> {
			if (s == Source.WIKI && !wikiEnabled) return;
			if (source != s) {
				setupEpoch++;
				clearSwap();
				retirePlanRequest();
				bankPlan.forgetPrevious(); // another gear source retires any Updating display
				planDetailsOpen = false;
			}
			source = s;
			showDifferences = false;
			refreshBody();
			restore(this, bodyControl("outfit-source"), null);
		}) {
			@Override public boolean selectWithKeyChar(char key) {
				// Keep keyboard type-ahead inside the deliberately opened selector.
				return isPopupVisible() && super.selectWithKeyChar(key);
			}

			@Override protected boolean processKeyBinding(javax.swing.KeyStroke stroke,
					java.awt.event.KeyEvent event, int condition, boolean pressed) {
				if (!isPopupVisible() && stroke.getModifiers() == 0) {
					switch (stroke.getKeyCode()) {
						case java.awt.event.KeyEvent.VK_UP:
						case java.awt.event.KeyEvent.VK_DOWN:
						case java.awt.event.KeyEvent.VK_LEFT:
						case java.awt.event.KeyEvent.VK_RIGHT:
							return false;
						default:
							break;
					}
				}
				return super.processKeyBinding(stroke, event, condition, pressed);
			}
		};
		sources.setName("outfit-source");
		sources.restore(source);
		prep.addAll(note(ui, "Gear source"), sources, styleButtons());
		if (context.snapshot().scope().live()) {
			RButton toggle = button(ui, "Wiki Recommended: " + (wikiEnabled ? "On" : "Off"), "outfit-wiki-toggle", () -> {
				var scope = context.snapshot().scope();
				if (disposed || !scope.live()) return;
				context.outfitPreferences().setWikiEnabled(scope, !wikiEnabled);
				wikiEnabled = context.outfitPreferences().wikiEnabled(scope);
				setupEpoch++;
				if (!wikiEnabled && source == Source.WIKI) {
					clearSwap();
					retirePlanRequest();
					bankPlan.forgetPrevious();
					source = Source.BANK;
				}
				refreshBody();
			});
			prep.add(new Expandable(ui, "Outfitter Settings", toggle));
		}
		switch (source) {
			case WIKI:
				prep.add(title(ui, example == null ? "No verified loadout fixture" : example.label));
				prep.add(example == null ? note(ui, "No equipment or supply plan recovered.") : preparationCheck(example));
				break;
			case BANK:
				if (activity()) { prep.add(note(ui, "Best in Bank unavailable for this activity.")); break; }
				JComponent objective = objectiveControl();
				if (objective != null) prep.add(objective);
				JComponent switchLimit = switchLimitControl();
				if (switchLimit != null) prep.add(switchLimit);
				requestBankPlan(context.snapshot());
				break;
			case CUSTOM:
				if (storesSetups()) { customSetups(prep, example); break; }
				prep.add(title(ui, kit == null ? "No saved custom setup" : "Custom · session demo"));
				prep.add(note(ui, kit == null ? "No setup captured here." : "Explicit copy of archived example; no account evidence."));
				if (example != null) prep.add(button(ui, kit == null ? "Copy example as demo setup" : "Clear demo setup", "outfit-custom", () -> {
					if (kit == null) copiedKits.add(kitKey());
					else copiedKits.remove(kitKey());
					refreshBody();
					restore(this, bodyControl("outfit-custom"), null);
				}));
				break;
			default: throw new AssertionError(source);
		}
		if (source == Source.WIKI && kit != null) addSwitches(prep, kit);
		body.add(prep);
		offerBankPreparation();

		CombatAdvisor.Plan plan = source == Source.BANK ? currentBankPlan() : null;
		CombatAdvisor.Plan updating = source == Source.BANK && plan == null ? updatingBankPlan() : null;
		showingUpdatingPlan = updating != null;
		JLabel badge = plan != null || showingUpdatingPlan ? readinessBadge(plan == null ? null : plan.status,
			plan != null && plan.provisionalReady()) : null;
		Card equipment = card("Equipment", true, badge);
		Expandable details = source == Source.BANK ? bankEquipmentDetails(equipment, plan, updating, risk) : null;
		equipment.add(note(ui, kit == null ? "Unknown" : styleLabel()));
		CombatAdvisor.Plan displayed = plan == null ? updating : plan;
		boolean bank = source == Source.BANK;
		equipment.add(grid(kit == null ? Collections.nCopies(11, Slot.UNKNOWN) : kit.gear, true,
			bank && kit != null && displayed != null ? displayed.gear : List.of(), bank));
		if (details != null) equipment.add(details);
		if (!bank) equipment.add(note(ui, "? Unknown · blank = known empty · sprite = supplied"));
		body.add(equipment);

		Card inventory = card("Inventory");
		long supplied = kit == null ? 0 : kit.inventory.stream().filter(s -> s.state == Slot.State.SUPPLIED).count();
		if (kit != null) inventory.add(note(ui, supplied + " / 28"));
		if (bank && plan != null && !plan.readiness.isEmpty()) inventory.add(note(ui, plan.readiness.get(0)));
		List<Slot> inventorySlots = kit == null ? Collections.nCopies(28, Slot.UNKNOWN) : kit.inventory;
		inventory.add(grid(inventorySlots, false, bank && kit != null && displayed != null ? displayed.inventory : List.of(), bank));
		body.add(inventory);
		addGearSwaps(kit == null ? null : plan, controls);

		body.add(prepNotes(example, kit));
		if (!activity()) body.add(rareDrops());
		revalidate();
		repaint();
	}

	private void addGearSwaps(CombatAdvisor.Plan plan, long controls) {
		SwapHighlight.Selection active = swapHighlight == null ? null : swapHighlight.selected();
		boolean hasSets = swapHighlight != null && plan != null && !plan.swapSets.isEmpty();
		List<String> instructions = plan == null ? List.of() : plan.switches.stream()
			.filter(instruction -> !instruction.equals("Armour switch")).collect(Collectors.toList());
		if (!hasSets && active == null && instructions.isEmpty()) return;
		StackPanel swaps = new StackPanel(4);
		for (String instruction : instructions) swaps.add(note(ui, instruction));
		if (hasSets || active != null) {
			TextBlock status = note(ui, "");
			RButton clear = new RButton(ui, "Clear highlight");
			clear.setName("outfit-clear-swap");
			Runnable update = () -> {
				SwapHighlight.Selection selection = swapHighlight.selected();
				status.setText(selection == null ? "" : "Highlighting " + swapName(selection.set));
				status.setVisible(selection != null);
				clear.setEnabled(selection != null);
			};
			if (hasSets) {
				long epoch = swapEpoch;
				String key = bankKey();
				for (CombatAdvisor.SwapSet set : plan.swapSets) {
					RButton button = new RButton(ui, "Highlight swap · " + swapName(set));
					button.addActionListener(event -> {
						if (disposed || controls != swapControls || source != Source.BANK || !key.equals(bankKey())) return;
						if (trackPlanningScope(context.snapshot())) { refreshBody(); return; }
						CombatAdvisor.Plan current = currentBankPlan();
						if (current != null && current.swapSets.contains(set)
							&& swapHighlight.select(epoch, this, context.snapshot().scope(), set,
								CombatEvidence.swapAuthority(evidence(context.snapshot())), context.combatAdvisor()::resolveSwapItem)) highlightPlanKey = key;
						update.run();
					});
					swaps.add(button);
				}
			}
			clear.addActionListener(event -> {
				if (controls == swapControls) clearSwap();
				update.run();
			});
			swaps.add(status);
			swaps.add(clear);
			update.run();
		}
		Expandable details = new Expandable(ui, "Gear swaps", swaps);
		details.setName("outfit-gear-swaps");
		details.setExpanded(swapsOpen);
		details.addExpansionListener(open -> swapsOpen = open);
		body.add(card(null).addAll(details));
	}

	private static String swapName(CombatAdvisor.SwapSet set) {
		return set.label.equalsIgnoreCase(set.style) ? set.style : set.style + " · " + set.label;
	}

	private void clearSwap() {
		highlightPlanKey = null;
		if (swapHighlight != null) swapHighlight.clear(this);
	}

	private Expandable bankEquipmentDetails(Card equipment, CombatAdvisor.Plan plan, CombatAdvisor.Plan updating,
			WildernessSafety.Result risk) {
		if (!bankPermitted()) {
			equipment.add(note(ui, WildernessWarnings.restriction(risk, context.wildernessSettings())));
			return null;
		}
		if (plan == null && updating == null) {
			bankTitle = note(ui, bankStatus());
			equipment.add(bankTitle);
			return null;
		}
		if (updating != null) {
			equipment.add(note(ui, "Showing the previous bank or inventory result while Best in Bank updates. Saving waits for the new plan."));
		}
		PrepSections sections = PrepSections.of(plan == null ? updating : plan);
		StackPanel details = new StackPanel(4);
		for (String line : sections.folded) details.add(note(ui, line));
		Expandable more = new Expandable(ui, sections.foldTitle(), details);
		more.setName("outfit-plan-details");
		more.setExpanded(planDetailsOpen);
		more.addExpansionListener(open -> planDetailsOpen = open);
		if (plan != null && sections.action != null) {
			equipment.add(button(ui, sections.action, "outfit-readiness-action", () -> {
				more.setExpanded(true);
				SwingUtilities.invokeLater(() -> {
					JComponent summary = more.summary();
					if (!more.isShowing()) return;
					summary.scrollRectToVisible(new Rectangle(0, 0, summary.getWidth(), summary.getHeight()));
					summary.requestFocusInWindow();
				});
			}));
		}
		return more;
	}

	private JLabel readinessBadge(CombatAdvisor.Plan.Status status, boolean provisional) {
		String label = status == null ? "Updating" : status.label;
		String mark = "";
		Color color = ui.palette().muted;
		if (provisional) {
			// Owner live audit 2026-12-12: the same verdict as Bandit's Bounties. Checks remain, so never "✓ Ready".
			label = status == CombatAdvisor.Plan.Status.VIABLE_ALTERNATIVE ? "Viable alternative" : "Provisional";
			color = ui.palette().accent;
		} else if (status == CombatAdvisor.Plan.Status.RECOMMENDED || status == CombatAdvisor.Plan.Status.VIABLE_ALTERNATIVE) {
			label = status == CombatAdvisor.Plan.Status.RECOMMENDED ? "Ready" : "Viable alternative";
			mark = "✓ ";
			color = ui.palette().active;
		} else if (status == CombatAdvisor.Plan.Status.NOT_READY || status == CombatAdvisor.Plan.Status.NOT_VIABLE) {
			label = "Not ready";
			mark = "× ";
			color = ui.palette().unavailable;
		} else if (status == CombatAdvisor.Plan.Status.INSUFFICIENT_EVIDENCE) {
			label = "Unverified";
		}
		String text = label;
		String prefix = mark;
		JLabel badge = new JLabel() {
			@Override public Font getFont() { return OutfitPanel.this.ui.font(FontRole.SMALL); }

			@Override public String getText() {
				return getFont().canDisplayUpTo(prefix) == -1 ? prefix + text : text;
			}
		};
		badge.setName("outfit-readiness");
		badge.setForeground(color);
		badge.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(color),
			BorderFactory.createEmptyBorder(1, 4, 1, 4)));
		return badge;
	}

	/**
	 * BIB-001.4 (PAR-05): offer the player's own bank controls exactly what is shown: the current Best in Bank plan (never
	 * an updating, Not ready-without-equipment, Off or other-mode result) or the chosen saved setup, for this signed-in
	 * account. Anything else, including Wiki Recommended reference gear, withdraws the offer. BIB-002: only under
	 * standard rules; under Wilderness or unknown-encounter rules nothing is offered, not even a saved setup, because the
	 * Outfitter's death-outcome warning for it is not carried into the bank.
	 */
	private void offerBankPreparation() {
		BankPreparation.Board board = context.bankPreparation();
		FixtureSnapshot s = context.snapshot();
		trackPlanningScope(s);
		if (!s.scope().live() || activity() || !bankPermitted()) {
			clearSwap();
			retirePlanRequest();
			board.retract();
			return;
		}

		String account = s.scope().account();
		if (source == Source.CUSTOM && storesSetups()) {
			CombatAdvisor.Loadout loadout = chosenSetup();
			BankPreparation savedPreparation = loadout == null ? null : BankPreparation.of(account, s.scope().epoch(),
				null, loadout.name, loadout.gear, loadout.inventory, null);
			if (savedPreparation != null) {
				board.savedSetup(savedPreparation);
				return;
			}
		}
		if (source != Source.BANK || !bankSupportsSelectedStyles()) {
			board.retract();
			return;
		}

		Boolean world = world(s);
		CombatAdvisor.Plan plan = currentBankPlan();
		CombatAdvisor.Mode mode = context.combatAdvisor().objective(account, name(selected));
		boolean qualified = world != null && acceptedPlanningBank(s.container(Container.BANK));
		BankPreparation preparation = null;
		if (qualified && plan != null && plan.showsEquipment()) {
			String title = name(selected) + " · " + styleLabel() + " · Best in Bank";
			preparation = BankPreparation.of(account, s.scope().epoch(), world,
				title + (mode == null ? "" : " (" + mode.label + ")"), plan.gear, plan.inventory, null);
		}
		BankPreparation.State state = preparationState(qualified, plan != null, preparation);
		if (state == BankPreparation.State.RETRACTED) {
			board.retract();
			return;
		}
		String key = bankKey();
		List<Object> evidence = evidence(s);
		board.bestInBank(state, new BankPreparation.PlanInput(s.scope(), s.generation(), bankPlan.requestId(key, evidence),
			key, evidence, s.container(Container.BANK).observedAt(), world, name(selected)), preparation);
	}

	/** A complete in-session capture is planning input. Native use still needs current-opening qualification. */
	static boolean acceptedPlanningBank(ContainerObservation bank) {
		return bank.state() == ContainerState.CURRENT || LiveSnapshots.bankCapturedThisSession(bank);
	}

	static BankPreparation.State preparationState(boolean qualified, boolean delivered, BankPreparation preparation) {
		if (!qualified) return BankPreparation.State.VERIFYING;
		if (preparation != null) return BankPreparation.State.READY;
		return delivered ? BankPreparation.State.RETRACTED : BankPreparation.State.PENDING;
	}

	/** The verified world kind of this reading (true = members), or null when not observed. */
	private static Boolean world(FixtureSnapshot s) {
		return s.membersWorld().status() == com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.VERIFIED ? s.membersWorld().value() : null;
	}

	private String bankStatus() {
		if (!bankPermitted()) return risk().wilderness() && context.wildernessSettings().enabled() ? "Best in Bank is setting up" : "Best in Bank is off";
		ContainerState bank = context.snapshot().container(Container.BANK).state();
		if (bank == ContainerState.UNAVAILABLE) return "Bank snapshot unavailable";
		if (selectedStyles().size() > 1 && !bankSupportsSelectedStyles())
			return "Select the remaining style for this swap";
		return bankSupportsSelectedStyles() && context.snapshot().scope().live()
			? "Preparing Best in Bank…" : "No account-aware plan available";
	}

	/** BIB-003: the plan key includes this boss's objective, so a change of objective retires the shown plan. */
	private String bankKey() {
		String key = selected.key + "|" + String.join("+", selectedStyles()) + "|" + bankMode() + "|" + switchLimit();
		return risk().wilderness() ? key + "|" + gg.feral.burrow.core.WildernessBestInBankPolicy.revision() : key;
	}

	/** BIB-003.2: this boss's switch limit for the live account (0 = no limit); part of the plan key. */
	private int switchLimit() {
		FixtureSnapshot s = context.snapshot();
		return s.scope().live() ? context.combatAdvisor().switchLimit(s.scope().account(), name(selected)) : 0;
	}

	/**
	 * BIB-003.2: the player's maximum equipment actions in any one style change, for this account and boss. Shown only
	 * where the plan changes combat style; the planner enforces it while searching. Offered values and the default
	 * (no limit) are proposals for owner review.
	 */
	private JComponent switchLimitControl() {
		CombatAdvisor advisor = context.combatAdvisor();
		FixtureSnapshot s = context.snapshot();
		String boss = name(selected);
		if (!s.scope().live() || !advisor.storesSettings() || !bankPermitted()
				|| (selectedStyles().size() == 1 ? !advisor.switchesStyles(boss, style()) : !bankSupportsSelectedStyles())) return null;
		if (advisor.objective(s.scope().account(), boss) == null) return null; // shown once the account's choices are read
		int current = advisor.switchLimit(s.scope().account(), boss);
		RDropdown<Integer> pick = new RDropdown<>(ui, "Switch limit", CombatAdvisor.SWITCH_LIMITS,
			n -> n == 0 ? "No limit" : n + (n == 1 ? " equipment action" : " equipment actions"), n -> {
			FixtureSnapshot now = context.snapshot();
			if (!now.scope().live() || n == advisor.switchLimit(now.scope().account(), boss)) return;
			advisor.setSwitchLimit(now, boss, n, () -> { });
			refreshBody(); // the plan key includes the limit: the plan for it is requested
			restore(this, bodyControl("outfit-switch-limit"), null);
		});
		pick.setName("outfit-switch-limit");
		pick.restore(CombatAdvisor.SWITCH_LIMITS.contains(current) ? current : 0);
		StackPanel box = new StackPanel(2);
		box.add(note(ui, "Most equipment changes per style change"));
		box.add(pick);
		box.add(note(ui, "Counted as equipment actions, as the planner counts them: a two-handed weapon removing a shield is not an extra action; ammunition is one action. Setups that need more are not chosen."));
		return box;
	}

	/** The live account's objective for this boss, or "?" while it is being read (nothing is planned until it is known). */
	private String bankMode() {
		CombatAdvisor.Mode m = context.combatAdvisor().objective(context.snapshot().scope().account(), name(selected));
		return m == null ? "?" : m.name();
	}

	/**
	 * BIB-003 (owner decision 2026-11-30): the objective for this account and this boss, chosen here and kept per account
	 * and boss. Balanced for any boss not yet chosen. There is no account-wide override.
	 */
	private JComponent objectiveControl() {
		CombatAdvisor advisor = context.combatAdvisor();
		FixtureSnapshot s = context.snapshot();
		if (!s.scope().live() || !advisor.storesSettings() || !bankPermitted()) return null;
		String boss = name(selected);
		CombatAdvisor.Mode current = advisor.objective(s.scope().account(), boss);
		RDropdown<CombatAdvisor.Mode> pick = new RDropdown<>(ui, "Objective", List.of(CombatAdvisor.Mode.values()), m -> m.label, m -> {
			FixtureSnapshot now = context.snapshot();
			if (!now.scope().live() || m == advisor.objective(now.scope().account(), boss)) return;
			advisor.setObjective(now, boss, m, () -> { });
			refreshBody(); // the plan key includes the objective: the plan for the new objective is requested
			restore(this, bodyControl("outfit-objective"), null);
		});
		pick.setName("outfit-objective");
		pick.setEnabled(current != null);
		if (current != null) pick.restore(current);
		TextBlock detail = note(ui, objectiveSummary(current));
		detail.setName("outfit-objective-detail");
		detail.setToolTipText(objectiveDetail(current));
		pick.setToolTipText(objectiveDetail(current));
		StackPanel box = new StackPanel(2);
		box.add(note(ui, "Objective (this account and boss)"));
		box.add(pick);
		box.add(detail);
		return box;
	}

	/** One short line under the objective picker; the full rule is in its tooltip. */
	static String objectiveSummary(CombatAdvisor.Mode mode) {
		if (mode == null) return "Reading this account's choice…";
		switch (mode) {
			case DPS: return "Highest damage your bank allows.";
			case DEFENSIVE: return "Protection with viable damage.";
			default: return "Damage, defence and prayer economy.";
		}
	}

	static String objectiveDetail(CombatAdvisor.Mode mode) {
		if (mode == null) return "Reading this account's choice…";
		switch (mode) {
			case DPS: return "DPS: the highest damage your bank allows. Empty armour slots take defence.";
			case DEFENSIVE: return "Prioritise encounter protection while retaining at least 80% of the search DPS. Survival is unmeasured.";
			default: return "Trade some damage for useful encounter defence and prayer savings. The limit varies by fight.";
		}
	}

	/** PLAY: named setups persist per account through the advisor; REVIEW keeps the approved session-only demo copy. */
	private boolean storesSetups() { return context.combatAdvisor().storesLoadouts() && context.snapshot().scope().live(); }

	private List<CombatAdvisor.Loadout> mySetups() {
		List<CombatAdvisor.Loadout> out = new ArrayList<>();
		if (saved == null || !saved.account.equals(context.snapshot().scope().account())) return out;
		for (CombatAdvisor.Loadout l : saved.all) if (l.encounter.equals(name(selected)) && l.style.equals(style())) out.add(l);
		return out;
	}

	private CombatAdvisor.Loadout chosenSetup() {
		List<CombatAdvisor.Loadout> mine = mySetups();
		String id = chosenSetup.get(kitKey());
		for (CombatAdvisor.Loadout l : mine) if (l.id.equals(id)) return l;
		return mine.isEmpty() ? null : mine.get(mine.size() - 1);
	}

	/**
	 * WILD-001: under Wilderness rules, the saved setup's Never Risk conflicts, estimated GP loss against the account's
	 * budget, and unknowns, as notes. The setup is never changed, and nothing reads as safe while anything is unknown.
	 */
	private void wildernessNotes(Card prep, CombatAdvisor.Loadout setup) {
		CombatAdvisor advisor = context.combatAdvisor();
		FixtureSnapshot s = context.snapshot();
		if (!s.scope().live()) return;
		if (advisor.neverRisk(s.scope().account()) == null) {
			advisor.loadWilderness(s, () -> {
				if (source == Source.CUSTOM && s.scope().equals(context.snapshot().scope())) refreshBody();
			});
			TextBlock reading = note(ui, "Reading your Never Risk items…");
			reading.setName("outfit-wilderness-check");
			prep.add(reading);
			return;
		}
		com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck check = advisor.wildernessCheck(s, setup.gear, setup.inventory);
		if (check == null) return;
		StackPanel box = new StackPanel(2);
		box.setName("outfit-wilderness-check");
		box.add(note(ui, "Wilderness check: " + check.verdict.label + "."));
		if (!check.neverRisk.isEmpty())
			box.add(note(ui, "Never Risk: " + String.join(", ", check.neverRisk) + ". Take this setup without them; it is not changed for you."));
		if (!check.unavailable.isEmpty())
			box.add(note(ui, "Not in your bank, inventory or worn items now: " + String.join(", ", check.unavailable) + "."));
		for (com.feralenterprises.raccoon.playtest.r02.shared.WildernessCheck.Scenario sc : check.scenarios)
			box.add(note(ui, sc.label + ": " + (sc.known() ? lossRange(sc.low, sc.high)
				: sc.low != null && sc.low > 0 ? "at least " + gp(sc.low) + " lost; the rest is unknown (" + sc.unknown + ")"
				: "unknown (" + sc.unknown + ")")));
		if (check.budget != null) box.add(note(ui, "Your GP-loss budget: " + gp(check.budget) + "."));
		for (String u : check.unknowns) box.add(note(ui, "Unknown: " + u + "."));
		prep.add(box);
	}

	private static String lossRange(long low, long high) {
		return low == high ? "estimated " + gp(high) + " lost" : "estimated " + gp(low) + " to " + gp(high) + " lost";
	}

	private static String gp(long amount) { return String.format(java.util.Locale.ROOT, "%,d GP", amount); }

	private void customSetups(Card prep, Kit example) {
		if (saved == null || !saved.account.equals(context.snapshot().scope().account())) {
			prep.add(title(ui, "Reading saved setups…"));
			if (!savedRequested) {
				savedRequested = true;
				context.combatAdvisor().loadouts(context.snapshot(), this::setupsArrived);
			}
			return;
		}
		List<CombatAdvisor.Loadout> mine = mySetups();
		CombatAdvisor.Loadout chosen = chosenSetup();
		prep.add(title(ui, chosen == null ? "No saved custom setup" : chosen.name));
		String setupSources = example == null ? "your worn gear and bag or Best in Bank" : "your gear and bag, Best in Bank or the Wiki example";
		prep.add(note(ui, !saved.readable ? "Saved setups exist but could not be read. Nothing is changed."
			: chosen == null ? "Save a setup from " + setupSources + ". Setups are kept for this account only."
			: bankPermitted() ? "Saved for this account. Ownership and stock are checked in Best in Bank."
			: "Saved for this account. Check the items and their death outcomes before taking this setup."));
		if (chosen != null && saved.readable && !bankPermitted()) wildernessNotes(prep, chosen);
		if (mine.size() > 1) {
			RDropdown<CombatAdvisor.Loadout> pick = new RDropdown<>(ui, "Saved setup", mine, l -> l.name, l -> {
				setupEpoch++;
				chosenSetup.put(kitKey(), l.id);
				refreshBody();
				restore(this, bodyControl("outfit-setup"), null);
			});
			pick.setName("outfit-setup");
			pick.restore(chosen);
			prep.add(pick);
		}
		RButton capture = button(ui, "Save worn gear and bag", "outfit-save-current", () -> captureSetup(null));
		capture.setToolTipText("Capture equipped items and all 28 inventory slots for this boss and style");
		capture.setEnabled(saved.readable);
		prep.add(capture);
		CombatAdvisor.Plan plan = currentBankPlan();
		if (plan == null) requestBankPlan(context.snapshot()); // Best in Bank for the current evidence, to save from
		boolean bankReady = bankReady(plan);
		RButton fromBank = button(ui, "Save owned plan items", "outfit-save-bank", () -> {
			// Checked at use: only the plan for the current evidence is ever saved.
			CombatAdvisor.Plan now = currentBankPlan();
			if (!bankReady(now)) {
				setupMessage = "Best in Bank changed with your bank or items. Save again once it is ready.";
				refreshBody();
				restore(this, bodyControl("outfit-source"), null);
				return;
			}
			saveSetup(fromPlan(now));
		});
		fromBank.setEnabled(saved.readable && bankReady);
		if (!bankReady) fromBank.setToolTipText(bankPermitted() ? "Open Best in Bank for this boss and style first"
			: WildernessWarnings.restriction(risk(), context.wildernessSettings()));
		prep.add(fromBank);
		if (example != null) {
			RButton fromWiki = button(ui, "Save Wiki example as setup", "outfit-save-wiki", () -> { if (wikiEnabled) saveSetup(fromKit(example)); });
			fromWiki.setEnabled(saved.readable);
			prep.add(fromWiki);
		}
		if (chosen != null) {
			RButton rename = button(ui, "Rename setup", "outfit-rename-setup", () -> confirmEdit(chosen, CombatAdvisor.Edit.RENAME));
			RButton update = button(ui, "Replace with worn and bag", "outfit-update-setup", () -> confirmEdit(chosen, CombatAdvisor.Edit.OVERWRITE));
			rename.setEnabled(saved.readable);
			update.setEnabled(saved.readable);
			prep.addAll(rename, update);
			RButton delete = button(ui, "Delete this setup", "outfit-delete-setup", () -> confirmEdit(chosen, CombatAdvisor.Edit.DELETE));
			delete.setEnabled(saved.readable);
			prep.add(delete);
		}
		if (!setupMessage.isEmpty()) prep.add(note(ui, setupMessage));
	}

	private static boolean bankReady(CombatAdvisor.Plan p) {
		return p != null && p.recommendable() && p.gear.stream().anyMatch(c -> c.kind == CombatAdvisor.Cell.Kind.OWNED);
	}

	private void confirmEdit(CombatAdvisor.Loadout target, CombatAdvisor.Edit edit) {
		long token = setupEpoch;
		boolean rename = edit == CombatAdvisor.Edit.RENAME;
		String message = rename ? "New setup name" : edit == CombatAdvisor.Edit.DELETE
			? "Delete " + target.name + "?" : "Replace " + target.name + " with worn gear and inventory?";
		javax.swing.JOptionPane editor = new javax.swing.JOptionPane(message, javax.swing.JOptionPane.QUESTION_MESSAGE,
			javax.swing.JOptionPane.OK_CANCEL_OPTION);
		if (rename) { editor.setWantsInput(true); editor.setInitialSelectionValue(target.name); }
		setupDialog = editor.createDialog(this, "Outfitter");
		try { setupDialog.setVisible(true); }
		finally { setupDialog.dispose(); setupDialog = null; }
		if (token != setupEpoch || disposed || chosenSetup() != target
				|| !Integer.valueOf(javax.swing.JOptionPane.OK_OPTION).equals(editor.getValue())) return;
		if (edit == CombatAdvisor.Edit.OVERWRITE) captureSetup(target);
		else if (!rename || editor.getInputValue() instanceof String)
			editSetup(edit, target, null, rename ? (String) editor.getInputValue() : null);
	}

	private void captureSetup(CombatAdvisor.Loadout target) {
		long token = ++setupEpoch;
		FixtureSnapshot s = context.snapshot();
		String key = kitKey();
		context.combatAdvisor().captureLoadout(s, name(selected), style(), input -> {
			if (token != setupEpoch || disposed || !s.scope().equals(context.snapshot().scope())
					|| source != Source.CUSTOM || !key.equals(kitKey())) return;
			if (input == null) {
				setupMessage = "Worn gear or inventory unavailable. Nothing saved. Retry after login.";
				refreshBody();
				return;
			}
			editSetup(target == null ? CombatAdvisor.Edit.SAVE : CombatAdvisor.Edit.OVERWRITE, target, input, null);
		});
	}

	private void saveSetup(CombatAdvisor.Loadout l) {
		editSetup(CombatAdvisor.Edit.SAVE, null, l, null);
	}

	private void editSetup(CombatAdvisor.Edit edit, CombatAdvisor.Loadout target, CombatAdvisor.Loadout input, String newName) {
		if (disposed || source != Source.CUSTOM || saved == null || !saved.readable || !storesSetups()) return;
		String key = kitKey();
		long token = ++setupEpoch;
		java.util.Set<String> before = new HashSet<>();
		for (CombatAdvisor.Loadout o : saved.all) before.add(o.id);
		context.combatAdvisor().editLoadout(context.snapshot(), saved, edit, target, input, newName, () -> token == setupEpoch, r -> {
			if (disposed || !r.account.equals(context.snapshot().scope().account())) return;
			if (token != setupEpoch || !key.equals(kitKey())) {
				saved = null;
				savedRequested = false;
				if (source == Source.CUSTOM) refreshBody();
				return;
			}
			String added = null;
			if (r.changed) for (CombatAdvisor.Loadout o : r.all) if (!before.contains(o.id)) added = o.id;
			setupsChanged(r, key, added);
		});
	}

	private void setupsArrived(CombatAdvisor.Loadouts r) {
		if (!r.account.equals(context.snapshot().scope().account())) return; // a retired page has no account
		saved = r;
		if (source == Source.CUSTOM) refreshBody();
	}

	private void setupsChanged(CombatAdvisor.Loadouts r, String key, String chosenId) {
		if (!r.account.equals(context.snapshot().scope().account())) return;
		saved = r; // the store's own view after the change (an unreadable store says so and refuses writes)
		if (chosenId != null) chosenSetup.put(key, chosenId);
		setupMessage = r.message;
		if (source == Source.CUSTOM) {
			refreshBody();
			restore(this, bodyControl("outfit-source"), null);
		}
	}

	/** Best in Bank's owned items as a setup: anything not owned is left empty, never saved as an item. */
	private CombatAdvisor.Loadout fromPlan(CombatAdvisor.Plan p) {
		return new CombatAdvisor.Loadout("", "", name(selected), style(), ownedOnly(p.gear), ownedOnly(p.inventory));
	}

	private static List<CombatAdvisor.Cell> ownedOnly(List<CombatAdvisor.Cell> cells) {
		List<CombatAdvisor.Cell> out = new ArrayList<>();
		for (CombatAdvisor.Cell c : cells) out.add(c.kind == CombatAdvisor.Cell.Kind.OWNED ? c : new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		return out;
	}

	/** The Wiki example as a setup: its supplied items; unverified example slots are left empty. */
	private CombatAdvisor.Loadout fromKit(Kit k) {
		return new CombatAdvisor.Loadout("", "", name(selected), style(), kitCells(k.gear), kitCells(k.inventory));
	}

	private List<CombatAdvisor.Cell> kitCells(List<Slot> slots) {
		List<CombatAdvisor.Cell> out = new ArrayList<>();
		for (Slot s : slots) out.add(s.state == Slot.State.SUPPLIED
			? new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.OWNED, s.id, s.quantity, s.id, itemName(s.id), "")
			: new CombatAdvisor.Cell(CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", ""));
		return out;
	}

	/** The evidence key of a snapshot (cached for the current one). */
	private List<Object> evidence(FixtureSnapshot s) {
		if (s != evidenceOf) { evidenceOf = s; evidence = com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence.key(s); }
		return evidence;
	}

	/** The delivered plan, only while it is for this encounter and style and the current evidence. */
	private CombatAdvisor.Plan currentBankPlan() {
		return bankPermitted() ? bankPlan.current(bankKey(), evidence(context.snapshot())) : null;
	}

	/** Asks Burrow's planner for this encounter and style; the advisor fences delivery to the same account and evidence. */
	/** The previous result for this account, login, boss and style while a new plan is prepared; never saved. */
	private CombatAdvisor.Plan updatingBankPlan() {
		return bankPermitted() ? bankPlan.updating(bankKey(), evidence(context.snapshot())) : null;
	}

	private boolean trackPlanningScope(FixtureSnapshot s) {
		long epoch = swapHighlight == null ? 0 : swapHighlight.epoch();
		boolean changed = swapEpoch != epoch || planningScope != null
			&& (!s.scope().equals(planningScope.scope()) || s.generation() != planningScope.generation());
		if (changed) {
			clearSwap();
			pendingPlan = null;
			bankPlan.clear();
		}
		swapEpoch = epoch;
		planningScope = s;
		return changed;
	}

	private void retirePlanRequest() {
		pendingPlan = null;
		bankPlan.retireRequest();
	}

	private void requestBankPlan(FixtureSnapshot s) {
		trackPlanningScope(s);
		if (!bankPermitted()) return;
		CombatAdvisor advisor = context.combatAdvisor();
		String boss = name(selected), key = bankKey();
		List<String> styles = selectedStyles();
		if (!bankSupportsSelectedStyles()) return;
		CombatAdvisor.Mode mode = advisor.objective(s.scope().account(), boss);
		if (mode == null) { // read once, then plan for the saved objective (never a guessed one)
			advisor.loadObjectives(s, () -> { if (bankPermitted()) refreshBody(); });
			return;
		}
		Object ev = evidence(s);
		if (bankPlan.current(key, ev) != null) return; // already planned from this evidence
		if (pendingPlan != null && pendingPlan.matches(key, ev)) return;
		BankPlanFence.Request r = bankPlan.request(key, ev);
		long requestedSwapEpoch = swapEpoch;
		pendingPlan = r;
		// Delivered on a later EDT turn: never re-entering refreshBody while it is building. Accepted only when the
		// boss/style and the evidence it was requested for are still current (a queued plan for older evidence is dropped).
		advisor.bestInBank(s, boss, styles, mode, plan -> SwingUtilities.invokeLater(() -> {
			if (pendingPlan != r || (swapHighlight != null && swapHighlight.epoch() != requestedSwapEpoch)) return;
			pendingPlan = null;
			if (!s.scope().equals(context.snapshot().scope()) || s.generation() != context.snapshot().generation()
					|| !bankPermitted() || source != Source.BANK && source != Source.CUSTOM) return;
			Boolean changed = bankPlan.deliver(r, plan, bankKey(), evidence(context.snapshot()));
			if (changed != null && swapHighlight != null) {
				SwapHighlight.Selection active = swapHighlight.selected();
				if (active != null && (!plan.showsEquipment() || plan.swapSets.stream().noneMatch(set ->
					set.style.equals(active.set.style) && set.label.equals(active.set.label)))) clearSwap();
			}
			if (Boolean.TRUE.equals(changed)) {
				refreshBody();
			} else if (changed != null) {
				offerBankPreparation();
			}
		}));
	}

	/** Only allocated items receive sprites. Slot explanations use the matching plan cells. */
	private Kit bankKit() {
		CombatAdvisor.Plan plan = currentBankPlan();
		if (plan == null) plan = updatingBankPlan(); // display only while the new plan is prepared
		if (plan == null || !plan.showsEquipment()) return null;
		return Kit.ofSlots(slots(plan.gear, 11), slots(plan.inventory, 28));
	}

	/**
	 * BIB-001: the Wiki reference is not a ceiling. A style is offered when an archived Wiki kit exists or, in Best in
	 * Bank, when the planner has a method for it (Wiki or engine-only). Package-visible for BestInBankSlotsTests.
	 */
	static boolean styleEnabled(boolean archivedKit, boolean plannerSupportsInBank) { return archivedKit || plannerSupportsInBank; }

	/** Package-visible for BestInBankSlotsTests. */
	static List<Slot> slots(List<CombatAdvisor.Cell> cells, int size) {
		List<Slot> out = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			CombatAdvisor.Cell c = i < cells.size() ? cells.get(i) : null;
			if (c == null) out.add(Slot.UNKNOWN);
			else if (c.kind == CombatAdvisor.Cell.Kind.OWNED && c.itemId > 0) out.add(Slot.owned(c.itemId, c.quantity));
			else if (c.kind == CombatAdvisor.Cell.Kind.EMPTY) out.add(Slot.EMPTY);
			else out.add(Slot.UNKNOWN);
		}
		return Collections.unmodifiableList(out);
	}

	private JComponent preparationCheck(Kit example) {
		if (example.checkIcon.startsWith("i") && example.checkIcon.matches("i[0-9]+\\.png")) {
			int id = Integer.parseInt(example.checkIcon.substring(1, example.checkIcon.length() - 4));
			return new PictureRow(livePicture(ui, () -> itemSprite(id), itemName(id), 17, 17),
				note(ui, example.check), 17, 17, 5);
		}
		if (example.checkIcon.startsWith("s-") && example.checkIcon.endsWith(".png")) {
			String skill = example.checkIcon.substring(2, example.checkIcon.length() - 4);
			return new PictureRow(picture(ui, context.assets().skillIcon(skill), skill, 17, 17),
				note(ui, example.check), 17, 17, 5);
		}
		return note(ui, example.check);
	}

	private ColumnsPanel styleButtons() {
		ColumnsPanel row = new ColumnsPanel(3, 3);
		List<String> chosen = selectedStyles();
		List<List<String>> combinations = switchStyleCombinations();
		for (String style : STYLES) {
			String label = CombatCatalog.styleName(style);
			boolean documented = selected.approaches.contains(style);
			Color accent = documented ? styleAccent(style) : null;
			int spriteId = styleSpriteId(style);
			BufferedImage fallback = styleIcon(context.assets(), style);
			boolean showIcon = context.snapshot().scope().live() || fallback != null;
			RButton button = new RButton(ui, showIcon ? "" : label) {
				@Override public int heightForWidth(int width) { return showIcon ? 46 : super.heightForWidth(width); }
				@Override protected void paintComponent(Graphics g) {
					super.paintComponent(g);
					Graphics2D copy = Paints.prepare(g);
					BufferedImage nativeIcon = showIcon ? itemSprite(spriteId) : null;
					BufferedImage icon = nativeIcon == null ? fallback : nativeIcon;
					if (icon != null) {
						if (!isEnabled()) copy.setComposite(java.awt.AlphaComposite.SrcOver.derive(0.45f));
						drawFitted(copy, icon, (getWidth() - 24) / 2, 4, 24, 24);
						copy.setFont(OutfitPanel.this.ui.font(FontRole.SMALL));
						copy.setColor(isSelected() ? OutfitPanel.this.ui.palette().accent : OutfitPanel.this.ui.palette().muted);
						java.awt.FontMetrics metrics = copy.getFontMetrics();
						copy.drawString(label, (getWidth() - metrics.stringWidth(label)) / 2, getHeight() - 9);
						copy.setComposite(java.awt.AlphaComposite.SrcOver);
					} else if (showIcon) {
						copy.setFont(OutfitPanel.this.ui.font(FontRole.SMALL));
						copy.setColor(OutfitPanel.this.ui.palette().muted);
						java.awt.FontMetrics metrics = copy.getFontMetrics();
						copy.drawString(label, (getWidth() - metrics.stringWidth(label)) / 2, (getHeight() + metrics.getAscent() - metrics.getDescent()) / 2);
					}
					if (accent != null) {
						copy.setColor(accent);
						copy.fillRoundRect(5, getHeight() - 5, Math.max(0, getWidth() - 10), 2, 2, 2);
					}
					copy.dispose();
				}
			};
			button.setName("outfit-style-" + style);
			button.setSelected(chosen.contains(style));
			boolean bank = source == Source.BANK && bankPermitted();
			boolean supported = bank && context.combatAdvisor().supports(name(selected), style);
			boolean swapStyle = combinations.stream().anyMatch(combo -> combo.contains(style));
			button.setEnabled(styleEnabled(selected.kits.containsKey(style), source == Source.CUSTOM || supported || swapStyle));
			button.getAccessibleContext().setAccessibleName(label);
			String hint = label + (documented ? " · documented in Boss Chronicle" : "");
			if (!button.isEnabled()) hint += bank ? " · no Best in Bank method" : " · no archived kit";
			else if (nextStyles(chosen, style, combinations).size() > 1 || chosen.size() > 1 && chosen.contains(style))
				hint += chosen.contains(style) ? " · remove from swap" : " · add to swap";
			button.setToolTipText(hint);
			button.addActionListener(event -> chooseStyles(nextStyles(chosen, style, combinations), style));
			button.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "chooseStyle");
			button.getActionMap().put("chooseStyle", new AbstractAction() {
				@Override public void actionPerformed(java.awt.event.ActionEvent e) { button.doClick(); }
			});
			row.add(button);
		}
		return row;
	}

	/** The scimitar, magic shortbow and mage's book used by Burrow's style controls. */
	private static int styleSpriteId(String style) {
		switch (style) {
			case "melee": return 4587;
			case "ranged": return 861;
			default: return 6889;
		}
	}

	private static Color styleAccent(String style) {
		switch (style) {
			case "melee": return new Color(0xD85A50);
			case "ranged": return new Color(0x53B87A);
			default: return new Color(0x5B9EE5);
		}
	}

	private static List<String> nextStyles(List<String> chosen, String style, List<List<String>> combinations) {
		List<String> next = new ArrayList<>(chosen);
		if (next.remove(style)) return next.isEmpty() ? chosen : List.copyOf(next);
		next.add(style);
		return combinations.stream().anyMatch(combo -> combo.containsAll(next)) ? List.copyOf(next) : List.of(style);
	}

	private void chooseStyle(String style) {
		chooseStyles(List.of(style), style);
	}

	private void chooseStyles(List<String> chosen, String focus) {
		if (!chosen.equals(selectedStyles())) {
			setupEpoch++;
			clearSwap();
			retirePlanRequest();
			planDetailsOpen = false;
			bankPlan.forgetPrevious();
		}
		styles.put(selected.key, chosen);
		showDifferences = false;
		refreshBody();
		restore(this, bodyControl("outfit-style-" + focus), null);
	}

	private void addSwitches(Card card, Kit kit) {
		boolean comparison = "compare-only".equals(selected.switchMode);
		List<String> targets = comparison
			? selected.kits.keySet().stream().filter(s -> !s.equals(style())).collect(Collectors.toList())
			: style().equals(selected.switchPrimary) ? selected.switchTargets : List.of();
		if (!targets.isEmpty()) {
			card.add(title(ui, comparison ? "Multi-style comparison" : "Hybrid switch preview"));
			card.add(note(ui, comparison ? "Separate archived kits. A combined 28-slot trip is not verified."
				: "Only matching items in the displayed inventory are marked packed. Switch coverage is incomplete."));
			for (String target : targets) {
				card.add(button(ui, "View " + CombatCatalog.styleName(target) + " kit", "outfit-compare-" + target, () -> chooseStyle(target)));
				if (showDifferences) {
					Kit other = selected.kits.get(target);
					for (int i = 0; i < SLOTS.length; i++) {
						Slot item = other.gear.get(i);
						if (item.state != Slot.State.SUPPLIED || item.id == kit.gear.get(i).id) continue;
						String status = comparison ? "compare only" : kit.packed(item.id) ? "in example inventory" : "not in example inventory";
						card.add(itemLine(item.id, SLOTS[i] + ": " + itemName(item.id) + " · " + status));
					}
				}
			}
			card.add(button(ui, (showDifferences ? "Hide" : "Show") + " switch differences", "outfit-switch", () -> {
				showDifferences = !showDifferences;
				refreshBody();
				restore(this, bodyControl("outfit-switch"), null);
			}));
		}
		if (!selected.switchSupplies.isEmpty()) {
			card.add(title(ui, "Archived switch supplies"));
			for (CombatCatalog.SwitchSupplies supplies : selected.switchSupplies) {
				String items = supplies.itemIds.stream().map(id -> itemName(id) + (kit.packed(id) ? " (packed)" : " (not packed)"))
					.collect(Collectors.joining(" · "));
				card.add(note(ui, supplies.role + ": " + items));
			}
			card.add(note(ui, "Profile evidence only; live readiness unknown."));
		}
	}

	private JComponent itemLine(int id, String text) {
		String name = itemName(id);
		return new PictureRow(livePicture(ui, () -> itemSprite(id), name, 24, 24), note(ui, text), 24, 24, 5);
	}

	private String itemName(int id) { return itemName(context.snapshot(), context.registry(), id); }
	static String itemName(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s,
			com.feralenterprises.raccoon.playtest.r02.fixture.Registry registry, int id) {
		com.feralenterprises.raccoon.playtest.r02.fixture.ObservedItem o = s != null && s.scope().live() ? s.observedItem(id) : null;
		if (o != null && o.name() != null && !o.name().isEmpty() && !"null".equals(o.name())) return o.name();
		return registry.itemName(id);
	}
	private final Runnable spriteLoaded = spriteRepaint(this);
	private static Runnable spriteRepaint(OutfitPanel page) {
		java.lang.ref.WeakReference<OutfitPanel> ref = new java.lang.ref.WeakReference<>(page);
		return () -> {
			OutfitPanel p = ref.get();
			if (p != null && p.isShowing()) javax.swing.SwingUtilities.invokeLater(p::repaint);
		};
	}
	private BufferedImage itemSprite(int id) { return itemSprite(ui.assets(), context.assets(), catalog, id, spriteLoaded); }
	static BufferedImage itemSprite(com.feralenterprises.raccoon.ui.asset.AssetProvider live,
			com.feralenterprises.raccoon.playtest.r02.shared.R02Assets frozen, CombatCatalog catalog, int id, Runnable onLoaded) {
		if (id <= 0) return null;
		BufferedImage n = live == null ? null : live.itemIcon(id, 1, onLoaded);
		if (n != null) return n;
		return catalog == null ? frozen.item(id) : catalog.itemImage(frozen, id);
	}
	static final class PrepSections {
		final List<String> folded = new ArrayList<>();
		String action;
		int checks;

		static PrepSections of(CombatAdvisor.Plan plan) {
			PrepSections s = new PrepSections();
			if (plan.headline != null && !plan.headline.isEmpty()) {
				String headline = java.util.Arrays.stream(plan.headline.split(" · "))
					.filter(part -> !part.matches("[0-9]+ checks?")).collect(Collectors.joining(" · "));
				if (!headline.isEmpty()) s.folded.add(headline);
			}
			if (plan.trust != null && !plan.trust.isEmpty()) s.folded.add(plan.trust);
			if (!plan.blockers.isEmpty()) s.action = "Review equipment blocker";
			else if (!plan.readiness.isEmpty()) {
				String first = plan.readiness.get(0);
				int colon = first.indexOf(':');
				s.action = colon > 0 && colon <= 26 ? "Check " + first.substring(0, colon).toLowerCase(Locale.ROOT)
					: "Review preparation";
			}
			new LinkedHashSet<>(plan.blockers).forEach(b -> s.folded.add("Blocked: " + b));
			new LinkedHashSet<>(plan.readiness).forEach(r -> s.folded.add("Prepare: " + r));
			new LinkedHashSet<>(plan.shortages).forEach(m -> s.folded.add("Short: " + m));
			Set<String> checks = new LinkedHashSet<>(plan.checks);
			checks.forEach(c -> s.folded.add("Check: " + c));
			s.checks = checks.size();
			return s;
		}

		String foldTitle() { return checks == 0 ? "Plan details" : "Plan details · " + checks + (checks == 1 ? " check" : " checks"); }
	}

	private JComponent prepNotes(Kit example, Kit kit) {
		StackPanel details = new StackPanel(4);
		if (source == Source.WIKI && example != null) {
			details.add(text(ui, example.note));
			details.add(note(ui, example.evidence));
			if (!example.issues.isEmpty()) details.add(note(ui, "Evidence conflicts: " + String.join("; ", example.issues)));
		} else if (source == Source.WIKI) {
			details.add(note(ui, "No encounter-specific loadout was recovered. Gear and supplies remain unknown."));
		} else if (source == Source.BANK) {
			details.add(note(ui, kit == null ? "Preparation requires a selected Best in Bank plan and verified account state."
				: "Sprites show allocated items. Hover a slot for its preparation details."));
			CombatAdvisor.Plan plan = currentBankPlan();
			if (kit != null && plan != null && plan.prePot != null) prePot(details, plan.prePot);
		} else if (storesSetups()) {
			details.add(note(ui, kit == null ? "Preparation is unknown without a custom loadout."
				: "Saved setup. Check requirements, supplies and route manually."));
		} else {
			details.add(note(ui, kit == null ? "Preparation is unknown without a custom loadout."
				: "This demo setup is session-only. Check requirements, supplies and route manually."));
		}
		addSource(details, ui, "Wiki strategy", source == Source.WIKI && example != null ? example.source : selected.strategySource);
		Expandable section = new Expandable(ui, "Preparation notes", details);
		section.setExpanded(notesOpen);
		section.addExpansionListener(open -> notesOpen = open);
		return card(null).addAll(section);
	}

	/** Burrow's pre-pot routine: ordered steps with their stock evidence; advisory only, nothing is withdrawn or drunk. */
	private void prePot(StackPanel details, CombatAdvisor.PrePot routine) {
		if (routine.steps.isEmpty()) return;
		JComponent heading = title(ui, selected != null && selected.key.endsWith("-moon") ? "Neypotzli supplies" : "Pre-pot routine");
		heading.setName("outfit-prepot");
		details.add(heading);
		for (CombatAdvisor.PrePot.Step st : routine.steps) {
			String line = st.order + ". " + st.label + (st.stock.isEmpty() ? "" : " · " + st.stock);
			details.add(st.itemId > 0 && "Owned".equals(st.stock) ? itemLine(st.itemId, line) : text(ui, line)); // a sprite only for an owned item
			if (!st.detail.isEmpty()) details.add(note(ui, st.detail));
		}
		for (String w : routine.warnings) details.add(note(ui, "Check: " + w));
		details.add(note(ui, "Advisory: boosts and account mode are not observed. Nothing is withdrawn or drunk for you."));
	}

	private JComponent rareDrops() {
		StackPanel details = new StackPanel(4);
		details.add(note(ui, "Archived notable-drop index. Live collection status and current rates are unverified."));
		for (CombatCatalog.Reward reward : selected.rewards) {
			String label = reward.name + (reward.condition.isEmpty() ? "" : " · " + reward.condition);
			details.add(reward.id == null ? text(ui, label) : itemLine(reward.id, label));
		}
		for (String gap : selected.rewardGaps) details.add(note(ui, "Not modelled: " + gap));
		addSource(details, ui, "Wiki drops", selected.rewardSource);
		Expandable section = new Expandable(ui, "Rare drops", details);
		section.setExpanded(dropsOpen);
		section.addExpansionListener(open -> dropsOpen = open);
		return card(null).addAll(section);
	}

	private JPanel grid(List<Slot> slots, boolean equipment) {
		return grid(slots, equipment, List.of(), false);
	}

	private JPanel grid(List<Slot> slots, boolean equipment, List<CombatAdvisor.Cell> recommendations, boolean accountInventory) {
		JPanel grid = new JPanel(new GridBagLayout());
		grid.setOpaque(false);
		grid.setName(equipment ? "outfit-paperdoll" : "outfit-inventory");
		grid.getAccessibleContext().setAccessibleName(equipment ? "11 equipment slots" : "28 inventory slots");
		for (int index = 0; index < slots.size(); index++) {
			String label = equipment ? SLOTS[index] : "Inventory " + (index + 1);
			Slot slot = slots.get(index);
			CombatAdvisor.Cell recommendation = index < recommendations.size() ? recommendations.get(index) : null;
			RButton control = slotButton(label, slot, recommendation, accountInventory);
			control.setName((equipment ? "gear-" : "inventory-") + index);
			if (!equipment && source == Source.BANK && recommendation != null && slot.state == Slot.State.SUPPLIED
					&& context.snapshot().scope().live() && context.combatAdvisor().storesSettings()) {
				gg.feral.burrow.inventory.SupplyCatalog.family(slot.id)
					.filter(gg.feral.burrow.inventory.SupplyCatalog::canExclude).ifPresent(family -> {
						javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
						javax.swing.JMenuItem exclude = new javax.swing.JMenuItem("Exclude " + family.name() + " from supply planning");
						FixtureSnapshot shown = context.snapshot();
						exclude.addActionListener(event -> {
							if (!shown.scope().equals(context.snapshot().scope())) return;
							context.combatAdvisor().excludeSupply(shown, family.key(), true, () -> {
								retirePlanRequest();
								bankPlan.clear();
								clearSwap();
								refreshBody();
							});
						});
						menu.add(exclude);
						control.setComponentPopupMenu(menu);
					});
			}
			GridBagConstraints c = new GridBagConstraints();
			c.gridx = equipment ? DOLL[index][0] : index % 4;
			c.gridy = equipment ? DOLL[index][1] : index / 4;
			c.insets = new Insets(2, 3, 2, 3);
			grid.add(control, c);
		}
		return grid;
	}

	private String slotStatus(Slot slot) {
		switch (slot.state) {
			case EMPTY: return "Confirmed empty";
			case UNKNOWN: return "Unknown · no source evidence";
			default: return itemName(slot.id) + (slot.quantity == 1 ? "" : " × " + quantity(slot.quantity));
		}
	}

	private RButton slotButton(String label, Slot slot, CombatAdvisor.Cell recommendation, boolean accountInventory) {
		CombatAdvisor.Cell.Warning warning = recommendation == null ? CombatAdvisor.Cell.Warning.NONE : recommendation.warning;
		String status = inventorySlotStatus(slot, recommendation);
		RButton control = new RButton(ui, "") {
			@Override public int heightForWidth(int width) { return 32; }
			@Override protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				Graphics2D copy = Paints.prepare(g);
				BufferedImage image = slot.state == Slot.State.SUPPLIED ? itemSprite(slot.id) : null;
				if (image != null) drawFitted(copy, image, (getWidth() - 34) / 2, (getHeight() - 30) / 2, 34, 30);
				else if (slot.state != Slot.State.EMPTY && !accountInventory) {
					String label = slot.state == Slot.State.UNKNOWN ? "?" : Integer.toString(slot.id);
					copy.setFont(OutfitPanel.this.ui.font(FontRole.QUANTITY));
					copy.setColor(OutfitPanel.this.ui.palette().muted);
					copy.drawString(label, (getWidth() - copy.getFontMetrics().stringWidth(label)) / 2, (getHeight() + copy.getFontMetrics().getAscent()) / 2);
				}
				if (slot.quantity > 1) {
					copy.setFont(OutfitPanel.this.ui.font(FontRole.QUANTITY));
					copy.setColor(ItemSlots.quantityColor(slot.quantity));
					copy.drawString(ItemSlots.quantityText(slot.quantity), 3, copy.getFontMetrics().getAscent() + 1);
				}
				if (warning != CombatAdvisor.Cell.Warning.NONE) {
					int x = getWidth() - 12;
					copy.setColor(warning == CombatAdvisor.Cell.Warning.SIGNIFICANT ? new Color(0xff655f) : new Color(0xffcf57));
					copy.fillPolygon(new int[]{x, x + 10, x + 5}, new int[]{11, 11, 2}, 3);
					copy.setColor(Color.BLACK);
					copy.drawLine(x + 5, 5, x + 5, 7);
					copy.fillRect(x + 5, 9, 1, 1);
				}
				copy.dispose();
			}
		};
		control.setPreferredSize(new Dimension(36, 32));
		control.setToolTipText(status.length() > 70 ? wrappedTooltip(label, status) : label + ": " + status);
		control.getAccessibleContext().setAccessibleName(label + ": " + status);
		control.addActionListener(event -> showSlot(control, label, slot, status));
		control.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "slot");
		control.getActionMap().put("slot", new AbstractAction() {
			@Override public void actionPerformed(java.awt.event.ActionEvent e) { control.doClick(); }
		});
		return control;
	}

	private static String wrappedTooltip(String label, String status) {
		return "<html><div width='235'>" + html(label) + ": " + html(status) + "</div></html>";
	}

	private static String html(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private String inventorySlotStatus(Slot slot, CombatAdvisor.Cell cell) {
		if (cell == null) return slotStatus(slot);
		switch (cell.kind) {
			case OWNED:
				if (cell.note.isBlank()) return slotStatus(slot);
				if (cell.warning == CombatAdvisor.Cell.Warning.NONE) return cell.name + ". " + cell.note;
				String severity = cell.warning == CombatAdvisor.Cell.Warning.SIGNIFICANT ? "Significant compromise. "
					: "Caution. ";
				return severity + cell.note;
			case NOT_OWNED:
				return (cell.name.isBlank() ? "Supply or switch not packed" : cell.name + " not packed") + descriptionSuffix(cell.note);
			case UNKNOWN:
				return (cell.name.isBlank() ? "Supply unverified" : cell.name + " unverified") + descriptionSuffix(cell.note);
			default: return slotStatus(slot) + descriptionSuffix(cell.note);
		}
	}

	private static String descriptionSuffix(String detail) {
		return detail.isBlank() ? "" : ". " + detail;
	}

	private void showSlot(JComponent opener, String label, Slot slot, String status) {
		slotScroll = position(this);
		slotOpener = opener;
		detail.removeAll();
		Card card = card("Slot details");
		card.add(title(ui, label));
		card.add(note(ui, status));
		if (slot.state == Slot.State.SUPPLIED) {
			card.add(itemLine(slot.id, "Item ID " + slot.id + " · Quantity " + quantity(slot.quantity)));
			card.add(note(ui, source == Source.BANK ? "Owned: observed in your bank, worn or carried."
				: source == Source.CUSTOM && storesSetups() ? "Saved in your custom setup. Ownership is checked in Best in Bank."
				: "Supplied by the selected setup. Account ownership is a separate observation."));
		}
		RButton close = button(ui, "Close", "outfit-slot-close", this::localBack);
		card.add(close);
		detail.add(card);
		detail.setVisible(true);
		revalidate();
		onBackChanged.run();
		SwingUtilities.invokeLater(() -> {
			if (slotOpener != opener || viewport(this) == null) return;
			detail.scrollRectToVisible(new java.awt.Rectangle(0, 0, detail.getWidth(), detail.getHeight()));
			close.requestFocusInWindow();
		});
	}

	private void closeSlot(boolean restoreFocus) {
		JComponent opener = slotOpener;
		Point scroll = slotScroll;
		slotOpener = null;
		slotScroll = null;
		detail.removeAll();
		detail.setVisible(false);
		revalidate();
		repaint();
		onBackChanged.run();
		if (restoreFocus) restore(this, opener, scroll);
	}

	private JComponent bodyControl(String name) {
		return find(body, name);
	}

	private static JComponent find(JComponent parent, String name) {
		for (java.awt.Component child : parent.getComponents()) {
			if (name.equals(child.getName())) return (JComponent) child;
			if (child instanceof JComponent) {
				JComponent found = find((JComponent) child, name);
				if (found != null) return found;
			}
		}
		return null;
	}

	@Override public boolean hasLocalBack() { return slotOpener != null; }
	@Override public void localBack() { if (slotOpener != null) closeSlot(true); }
	@Override public void setLocalBackListener(Runnable listener) { onBackChanged = listener; }

	@Override public void routeShown(RouteRequest request, boolean returning) {
		if (returning) return;
		setupEpoch++;
		if (request.param() != RouteRequest.Param.ENCOUNTER) {
			if (context.snapshot().scope().live() && !activity()) {
				if (source != Source.BANK) { clearSwap(); retirePlanRequest(); bankPlan.forgetPrevious(); planDetailsOpen = false; }
				source = Source.BANK;
				rememberBoss();
				refreshBody();
			}
			return;
		}
		String[] parts = request.paramId().split(":", -1);
		Encounter target = WildernessSafety.WILDERNESS_SLAYER.equals(request.paramId())
			? CombatCatalog.WILDERNESS_SLAYER : catalog.encounter(parts[0]);
		if (target == null) return;
		if (source != Source.BANK) { clearSwap(); retirePlanRequest(); bankPlan.forgetPrevious(); }
		source = Source.BANK;
		boolean wild = WildernessSafety.boss(context.snapshot(), target.key, target.category).wilderness();
		if (parts.length >= 2 && parts[1].equals("bank") && !wild && context.snapshot().scope().live()) {
			source = Source.BANK;
			List<String> requested = parts.length == 3 ? List.of(parts[2].split(",", -1)) : List.of();
			CombatAdvisor advisor = context.combatAdvisor();
			if (!requested.isEmpty() && (requested.size() == 1 ? advisor.supports(name(target), requested.get(0))
					: advisor.switchStyleCombinations(name(target)).contains(requested))) {
				styles.put(target.key, requested);
				source = Source.BANK;
			}
		}
		select(target);
		if (wild && parts.length == 2 && parts[1].equals("risk")) {
			riskOpen = true;
			refreshBody();
		}
	}
}
