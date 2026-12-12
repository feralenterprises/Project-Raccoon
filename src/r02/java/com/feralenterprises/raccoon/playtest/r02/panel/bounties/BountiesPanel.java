package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.BossingLadder;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

/** PLAY evaluates Chronicle encounters through Outfitter. REVIEW keeps the archived fixture board. */
final class BountiesPanel extends StackPanel implements LocalBack, Disposable {
	private final RouteContext context;
	private final UiContext uiContext;
	private final BountiesData data;
	private final Runnable textScaleChanged = this::render;
	private final SearchField search;
	private final Set<BountiesModel.Readiness> closed = new HashSet<>();
	private BountiesModel model;
	private final Map<String, CombatAdvisor.Plan> checked = new HashMap<>();
	private List<Object> evidence;
	private int generation;
	private long request;
	private List<String> inFlight;
	private String checking, checkingNote, chosenStyle;
	private final Timer objectivesPoll = new Timer(250, e -> resumeObjective());
	private final Timer timeout = new Timer(20_000, e -> checkTimedOut());
	private BountiesModel.Readiness filter;
	private String query = "", detail, focusAfter;
	private Runnable onBackChanged = () -> { };

	BountiesPanel(RouteContext context, BountiesData data) {
		super(7);
		this.context = context;
		this.uiContext = context.ui();
		this.data = data;
		setName("bounties");
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 6, 0));
		closed.add(BountiesModel.Readiness.OUTGROWN);
		closed.add(BountiesModel.Readiness.UNSUPPORTED);
		search = new SearchField(uiContext, "Find a boss", q -> {
			if (q.equals(query)) return;
			selected = null;
			query = q;
			searchClosed.clear();
			schedule();
			if (context.snapshot().scope().live()) { updateRows(); return; }
			focusAfter = "bb-search";
			render();
		});
		search.setName("bb-search");
		evidence = CombatEvidence.key(context.snapshot());
		generation = context.snapshot().generation();
		timeout.setRepeats(false);
		scan.setRepeats(false);
		refresh.setRepeats(false);
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0) return;
			if (disposed) return;
			if (isShowing()) {
				profiles.clear();
				checked.clear();
				winners.clear();
				attempted.clear();
				model = BountiesModel.of(context.snapshot(), data);
				render();
				schedule();
			} else { scan.stop(); refresh.stop(); retireCheck(); }
		});
		model = BountiesModel.of(context.snapshot(), data);
		render();
		context.onSnapshot(this::onSnapshot);
		uiContext.addChangeListener(textScaleChanged);
	}

	@Override public void dispose() {
		disposed = true;
		scan.stop();
		refresh.stop();
		retireCheck();
		uiContext.removeChangeListener(textScaleChanged);
	}

	BountiesModel model() { return model; }

	private final Map<String, List<List<String>>> profiles = new HashMap<>();
	private final Map<String, List<String>> winners = new HashMap<>();
	private final Map<String, Set<List<String>>> attempted = new HashMap<>();

	private final Timer scan = new Timer(90, event -> scanNext());
	private boolean disposed;
	private final StackPanel rows = new StackPanel(3);

	private final Timer refresh = new Timer(370, event -> updateRows());

	private void changed() {
		if (detail != null || !isShowing()) render();
		else if (!refresh.isRunning()) refresh.start();
	}

	void updateRows() {
		if (disposed || detail != null || !context.snapshot().scope().live()) return;
		rows.removeAll();
		populateRows();
		rows.revalidate();
		rows.repaint();
	}

	private String boss(BountiesData.Entry e) {
		return context.registry().encounter(e.outfitKey).map(d -> d.name()).orElse(e.name);
	}

	private boolean wild(BountiesData.Entry e) {
		return WildernessSafety.boss(context.snapshot(), e.outfitKey, e.category).wilderness();
	}

	private boolean eligible(BountiesModel.Result r) {
		return !wild(r.entry) && r.readiness != BountiesModel.Readiness.LOCKED
			&& !needsBank() && (r.entry.gate == null || context.snapshot().quest(r.entry.gate).status() == EvidenceStatus.VERIFIED
				&& context.snapshot().quest(r.entry.gate).value() == QuestState.COMPLETE);
	}

	private boolean needsBank() {
		ContainerState state = context.snapshot().container(Container.BANK).state();
		return state == ContainerState.INCOMPLETE || state == ContainerState.UNAVAILABLE;
	}

	private void schedule() {
		if (!disposed && isShowing() && detail == null && context.snapshot().scope().live()) scan.restart();
	}

	// One shared optimizer request at a time. Never run a full board through the EDT or while hidden.
	void scanNext() {
		if (disposed || !isShowing() || detail != null || checking != null || !context.snapshot().scope().live()) return;
		// Give each encounter a first pass before revisiting alternate styles.
		BountiesModel.Result next = null;
		int fewest = Integer.MAX_VALUE;
		for (BountiesModel.Result r : model.matches(null, query)) {
			if (!pending(r)) continue;
			int tried = attempted.getOrDefault(r.entry.key, Set.of()).size();
			if (r.entry.key.equals(selected)) { next = r; break; }
			if (tried < fewest) { next = r; fewest = tried; }
		}
		if (next == null) return;
		Set<List<String>> tried = attempted.getOrDefault(next.entry.key, Set.of());
		for (List<String> style : methods(next.entry)) {
			if (!tried.contains(style)) { checkReadiness(next.entry, style); return; }
		}
	}

	private static int priority(BountiesData.Entry e, CombatAdvisor.Plan p) {
		if (p == null) return 0;
		if (p.verifiedReady()) return 6;
		if (p.provisionalReady()) return 4;
		if (BountiesModel.liveStatus(e, p).readiness == BountiesModel.Readiness.REACH) return 5;
		if (BountiesModel.liveStatus(e, p).readiness == BountiesModel.Readiness.NOT_READY
				&& p.status != CombatAdvisor.Plan.Status.NOT_VIABLE) return 3;
		if (p.status == CombatAdvisor.Plan.Status.NOT_VIABLE) return 1;
		return 2;
	}

	private void openPlan(BountiesData.Entry e) {
		List<String> style = winners.get(e.key);
		if (style != null) context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER,
			e.outfitKey + ":bank:" + String.join(",", style));
	}

	private String explanation(BountiesModel.Result r) {
		BountiesData.Entry e = r.entry;
		if (r.entry.gate != null && r.readiness == BountiesModel.Readiness.UNKNOWN && context.snapshot().quest(r.entry.gate).status() != EvidenceStatus.VERIFIED) return "Check " + r.entry.gate;
		if (r.readiness == BountiesModel.Readiness.LOCKED) return "Complete " + e.gate + ".";
		if (wild(e)) return "Wilderness • Best in Bank is unavailable here.";
		if (!eligible(r)) return r.reason;
		if (methods(e).isEmpty()) return "No Best in Bank profile for this fight.";
		if (!checked.containsKey(e.key)) {
			if (e.key.equals(checking)) return "Checking your gear and supplies…";
			if (attempted.getOrDefault(e.key, Set.of()).containsAll(methods(e))) return "No result. Open to retry.";
			return "Waiting for Best in Bank.";
		}
		if (r.readiness == BountiesModel.Readiness.READY)
			return winners.get(e.key).stream().map(CombatCatalog::styleName).collect(java.util.stream.Collectors.joining(" + "));
		if (r.readiness == BountiesModel.Readiness.REACH)
			return checked.get(e.key).shortages.isEmpty() ? r.reason : restock(r.reason);
		return r.reason;
	}

	// Interpret only the planner's exact count format, after its substitution pass.
	private static String restock(String shortage) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("([^:]+): ([0-9]{1,9}) of ([0-9]{1,9})").matcher(shortage);
		if (m.matches()) {
			int missing = Integer.parseInt(m.group(3)) - Integer.parseInt(m.group(2));
			if (missing > 0) return m.group(1) + " · Bring " + missing + " more";
		}
		return shortage;
	}

	private static String label(BountiesModel.Readiness state) {
		switch (state) {
			case READY: return "Ready now";
			case REACH: return "One fix away";
			case UNKNOWN: return "Can’t verify yet";
			case LOCKED: return "Quest locked";
			default: return state.label;
		}
	}

	private String selected;
	private boolean allFights, evidenceOpen;
	private final Set<BountiesModel.Readiness> searchClosed = new HashSet<>();

	private boolean unsupported(BountiesModel.Result r) {
		return r.readiness == BountiesModel.Readiness.UNKNOWN && (wild(r.entry) || methods(r.entry).isEmpty());
	}

	private BountyTicket ticket(BountiesModel.Result r, boolean featured) {
		BountiesData.Entry e = r.entry;
		boolean ready = r.readiness == BountiesModel.Readiness.READY;
		int tier = BossingLadder.position(e.outfitKey).tier;
		String tag = tier == 0 ? "" : " · " + BossingLadder.label(tier);
		String action = ready ? "Open Best in Bank" : wild(e) ? "Wilderness risk"
			: unsupported(r) ? "Boss Chronicle" : "View checks";
		String hint = unsupported(r) ? (wild(e) ? "Wilderness rules" : "No supported setup") : explanation(r);
		if (r.readiness == BountiesModel.Readiness.PENDING)
			hint = e.key.equals(checking) ? "Checking setup…" : checked.containsKey(e.key) ? "Trying other styles…" : "Queued";
		else if (ready && featured) hint = "Ready with " + hint;
		else if (checked.containsKey(e.key) && checked.get(e.key).provisionalReady()) {
			hint = hint.contains("Weapon: Feral Gear Lab chose ") ? "Confirm weapon choice" : "Review setup checks";
		}
		List<String> styles = winners.getOrDefault(e.key,List.of());
		java.awt.image.BufferedImage icon = ready && styles.size()==1
			? com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.styleIcon(context.assets(),styles.get(0)) : null;
		BountyTicket row = new BountyTicket(uiContext, context.assets().portrait(e.outfitKey), icon, featured,
			new java.awt.Color(ready ? 0xb6dc92 : r.readiness == BountiesModel.Readiness.REACH ? 0xf2cd82 : 0xd5ccbd),
			e.name + (featured ? tag : ""), hint, action);
		row.setName(featured ? "bb-feature" : "bb-row-" + e.key);
		row.setSelected(!featured && e.key.equals(selected));
		row.getAccessibleContext().setAccessibleName((featured ? e.name + ", " + action : "Feature " + e.name) + ", "
			+ (unsupported(r) ? "Not evaluated yet" : label(r.readiness)) + ", " + hint);
		row.addActionListener(event -> {
			if (!featured) {
				selected = e.key;
				schedule();
				updateRows();
				JComponent target = find(rows, "bb-feature");
				if (target != null) {
					target.requestFocusInWindow();
					SwingUtilities.invokeLater(() -> target.scrollRectToVisible(new java.awt.Rectangle(target.getSize())));
				}
			} else if (ready) openPlan(e);
			else if (wild(e)) context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER, e.outfitKey + ":risk");
			else if (unsupported(r)) context.navigate(RouteId.CHRONICLE, RouteRequest.Param.ENCOUNTER, e.outfitKey);
			else openDetail(e.key);
		});
		return row;
	}

	private RButton strip(String id, String title, int color, boolean open, Runnable click) {
		RButton bar = new RButton(uiContext, title) {
			@Override protected void paintComponent(java.awt.Graphics graphics) {
				java.awt.Graphics2D g = (java.awt.Graphics2D)graphics.create();
				try {
					int w = getWidth(), h = getHeight();
					java.awt.Color base = new java.awt.Color(color);
					g.setPaint(new java.awt.GradientPaint(0, 0, base, w, h, base.darker().darker()));
					g.fillRect(0, 0, w, h);
					g.setColor(new java.awt.Color(hasFocus() || getModel().isRollover() ? 0xf6ce80 : 0x786042));
					g.drawRect(0, 0, w-1, h-1);
					g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
					g.setColor(new java.awt.Color(0xefd49c));
					int cy = h/2;
					if (open) g.fillPolygon(new int[]{6,16,11},new int[]{cy-2,cy-2,cy+4},3);
					else g.fillPolygon(new int[]{8,8,14},new int[]{cy-5,cy+5,cy},3);
					if (id.equals("bb-group-READY")) {
						g.setColor(new java.awt.Color(0xabe265));
						g.setStroke(new java.awt.BasicStroke(2.4f));
						g.drawPolyline(new int[]{w-19,w-15,w-7},new int[]{cy,cy+4,cy-5},3);
					} else if (id.equals("bb-group-REACH") || id.equals("bb-group-UNKNOWN")) {
						g.setFont(uiContext.font(FontRole.BODY).deriveFont(java.awt.Font.BOLD));
						g.drawString(id.equals("bb-group-REACH") ? "!" : "?", w-16, cy+5);
					}
					g.setFont(uiContext.font(FontRole.BODY).deriveFont(java.awt.Font.BOLD));
					g.setColor(new java.awt.Color(0xf7e7c9));
					java.awt.FontMetrics fm = g.getFontMetrics();
					List<String> lines = com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(getText(), fm, Math.max(1,w-44));
					int y = (h-lines.size()*fm.getHeight())/2 + fm.getAscent();
					for (String line : lines) { g.drawString(line,22,y); y += fm.getHeight(); }
				} finally { g.dispose(); }
			}
			@Override public int heightForWidth(int w) {
				java.awt.FontMetrics fm = getFontMetrics(uiContext.font(FontRole.BODY).deriveFont(java.awt.Font.BOLD));
				return 10 + fm.getHeight()*com.feralenterprises.raccoon.ui.layout.TextWrap.wrap(getText(),fm,Math.max(1,w-44)).size();
			}
		};
		bar.setName(id);
		bar.getAccessibleContext().setAccessibleName(title + (open ? ", expanded" : ", collapsed"));
		bar.addActionListener(event -> click.run());
		return bar;
	}

	private void liveBoard() {
		add(new BountyOffice(context.assets(), uiContext));
		FixtureSnapshot snapshot = context.snapshot();
		String bank = needsBank() ? "Scan bank" : snapshot.container(Container.BANK).state() == ContainerState.CURRENT
			? "Bank current" : "Saved bank";
		add(strip("bb-evidence", "Account data · " + bank, 0x493b2a, evidenceOpen, () -> {
			evidenceOpen = !evidenceOpen;
			focusAfter = "bb-evidence";
			render();
		}));
		if (evidenceOpen) {
			for (Container c : List.of(Container.BANK, Container.EQUIPMENT, Container.INVENTORY)) {
				var observation = snapshot.container(c);
				String state = observation.state().name().toLowerCase(java.util.Locale.ROOT);
				String when = observation.observedAt() == null ? "" : " · " + java.time.format.DateTimeFormatter
					.ofPattern("MMM d, HH:mm").withZone(java.time.ZoneId.systemDefault()).format(observation.observedAt());
				add(text("bb-source-" + c.name(), FontRole.SMALL, Tone.TEXT, CombatCatalog.styleName(c.name().toLowerCase(java.util.Locale.ROOT)) + " · " + state + when));
			}
		}
		List<String> options = new ArrayList<>(List.of("board","all"));
		for (BountiesModel.Readiness state : BountiesModel.SECTIONS)
			if (state != BountiesModel.Readiness.OUTGROWN) options.add(state.name());
		RDropdown<String> f = new RDropdown<>(uiContext, "Readiness", options,
			k -> k.equals("board") ? "Job board" : k.equals("all") ? "All fights" : label(BountiesModel.Readiness.valueOf(k)), k -> {
				allFights = k.equals("all");
				filter = allFights || k.equals("board") ? null : BountiesModel.Readiness.valueOf(k);
				selected = null;
				revalidate();
				updateRows();
			});
		f.setName("bb-filter");
		f.restore(filter == null ? (allFights ? "all" : "board") : filter.name());
		add(new BountyFilters(search, f));
		add(rows);
		updateRows();
	}

	private boolean pending(BountiesModel.Result r) {
		return isShowing() && r.readiness != BountiesModel.Readiness.READY && eligible(r)
			&& !attempted.getOrDefault(r.entry.key, Set.of()).containsAll(methods(r.entry));
	}

	private int boardRank(BountiesModel.Result r) {
		if (unsupported(r)) return 6;
		switch (r.readiness) {
			case READY: return 0;
			case REACH: return 1;
			case PENDING: return 2;
			case UNKNOWN: return 3;
			case NOT_READY: return 4;
			default: return 5;
		}
	}

	private void populateRows() {
		List<BountiesModel.Result> visible = new ArrayList<>();
		int remaining = 0;
		for (BountiesModel.Result r : model.matches(null, query)) {
			if (pending(r)) {
				remaining++;
				if (filter == null) visible.add(new BountiesModel.Result(r.entry, BountiesModel.Readiness.PENDING, ""));
			} else if ((filter == null || filter == r.readiness)
					&& (!unsupported(r) || allFights || !query.isBlank() && filter == null)) visible.add(r);
		}
		if (needsBank()) rows.add(text("bb-scan", FontRole.BODY, Tone.ACCENT, "Open your bank to check gear and supplies."));
		else if (remaining != 0) {
			BountiesModel.Result active = checking == null ? null : model.result(checking);
			String message = active == null ? "Checking setups" : "Checking " + active.entry.name;
			rows.add(text("bb-scan", FontRole.SMALL, Tone.MUTED, message + "  ·  " + remaining + " left"));
		}
		if (visible.isEmpty() && remaining == 0) rows.add(text("bb-empty", FontRole.SMALL, Tone.TEXT, "No matches. Try All fights."));
		BountiesModel.Result pick = null;
		for (BountiesModel.Result r : visible) {
			if (r.entry.key.equals(selected)) { pick = r; break; }
			if (pick == null || boardRank(r) < boardRank(pick)) pick = r;
		}
		if (pick != null) rows.add(ticket(pick, true));
		for (BountiesModel.Readiness state : List.of(BountiesModel.Readiness.READY, BountiesModel.Readiness.REACH,
				BountiesModel.Readiness.PENDING, BountiesModel.Readiness.UNKNOWN, BountiesModel.Readiness.NOT_READY, BountiesModel.Readiness.LOCKED,
				BountiesModel.Readiness.UNSUPPORTED)) {
			List<BountiesModel.Result> group = new ArrayList<>();
			for (BountiesModel.Result r : visible)
				if ((unsupported(r) ? BountiesModel.Readiness.UNSUPPORTED : r.readiness) == state) group.add(r);
			if (group.isEmpty()) continue;
			int color = state == BountiesModel.Readiness.READY ? 0x40572a
				: state == BountiesModel.Readiness.REACH ? 0x75561d : state == BountiesModel.Readiness.UNKNOWN ? 0x434956 : 0x584237;
			Set<BountiesModel.Readiness> folds = query.isBlank() ? closed : searchClosed;
			boolean open = !folds.contains(state);
			String key = "bb-group-" + state.name();
			rows.add(strip(key, label(state) + " (" + group.size() + ")", color, open, () -> {
				if (!folds.add(state)) folds.remove(state);
				updateRows();
				JComponent target = find(rows,key);
				if (target != null) target.requestFocusInWindow();
			}));
			if (open) {
				StackPanel list = new StackPanel(0);
				for (BountiesModel.Result r : group) list.add(ticket(r,false));
				rows.add(list);
			}
		}
	}

	private void onSnapshot(FixtureSnapshot s) {
		List<Object> current = CombatEvidence.key(s);
		if (generation == s.generation() && evidence.equals(current)) return;
		evidence = current;
		generation = s.generation();
		checked.clear();
		winners.clear();
		attempted.clear();
		retireCheck();
		schedule();
		model = BountiesModel.of(s, data, checked);
		render();
	}

	private void retireCheck() {
		request++;
		checking = null;
		checkingNote = null;
		timeout.stop();
		objectivesPoll.stop();
	}

	void checkTimedOut() {
		if (checking != null) attempted.computeIfAbsent(checking, k -> new HashSet<>()).add(inFlight);
		schedule();
		retireCheck();
		checkingNote = "No result arrived for this check. Try again or open Outfitter.";
		render();
	}

	private List<List<String>> methods(BountiesData.Entry entry) {
		return profiles.computeIfAbsent(entry.key, key -> supportedMethods(entry));
	}

	private List<List<String>> supportedMethods(BountiesData.Entry entry) {
		// Do not attribute a combined Kings setup to an individual King without an exact supported profile.
		CombatAdvisor advisor = context.combatAdvisor();
		List<List<String>> choices = new ArrayList<>();
		for (String style : List.of("melee", "ranged", "magic"))
			if (advisor.supports(boss(entry), style)) choices.add(List.of(style));
		choices.addAll(advisor.switchStyleCombinations(boss(entry)));
		choices.sort(java.util.Comparator.comparing(choice -> !String.join(" + ", choice).equals(entry.defaultStyle)));
		return choices;
	}

	private void resumeObjective() {
		if (!objectivesPoll.isRunning() || checking == null || disposed) return;
		FixtureSnapshot now = context.snapshot();
		BountiesModel.Result r = model.result(checking);
		if (r == null || generation != now.generation() || !evidence.equals(CombatEvidence.key(now))) return;
		if (context.combatAdvisor().objective(now.scope().account(), boss(r.entry)) == null) return;
		List<String> styles = inFlight;
		retireCheck();
		checkReadiness(r.entry, styles);
	}

	private void checkReadiness(BountiesData.Entry entry, List<String> styles) {
		FixtureSnapshot snapshot = context.snapshot();
		CombatAdvisor advisor = context.combatAdvisor();
		if (checking != null || !snapshot.scope().live() || !methods(entry).contains(styles)) return;
		BountiesModel.Result current = model.result(entry.key);
		if (current == null || !eligible(current)) return;
		List<Object> nextEvidence = CombatEvidence.key(snapshot);
		if (snapshot.generation() != generation || !evidence.equals(nextEvidence)) return;
		long token = ++request;
		checking = entry.key;
		inFlight = styles;
		checkingNote = null;
		timeout.restart();
		changed();
		String name = boss(entry);
		CombatAdvisor.Mode mode = advisor.objective(snapshot.scope().account(), name);
		if (mode == null) {
			// Outfitter may already be reading this account. Only the first requester gets a callback.
			objectivesPoll.start();
			advisor.loadObjectives(snapshot, () -> { if (token == request) resumeObjective(); });
			return;
		}
		advisor.bestInBank(snapshot, name, styles, mode, plan -> {
			FixtureSnapshot now = context.snapshot();
			if (token != request || !entry.key.equals(checking) || now.generation() != snapshot.generation()
					|| !nextEvidence.equals(CombatEvidence.key(now))) return;
			retireCheck();
			attempted.computeIfAbsent(entry.key, k -> new HashSet<>()).add(styles);
			schedule();
			if (plan != null) {
				CombatAdvisor.Plan old = checked.get(entry.key);
				if (styles.equals(winners.get(entry.key)) || priority(entry, plan) > priority(entry, old)) {
					checked.put(entry.key, plan);
					winners.put(entry.key, styles);
				}
				model = BountiesModel.of(now, data, checked);
				checkingNote = plan.headline;
			}
			changed();
		});
	}

	@Override public boolean hasLocalBack() { return detail != null; }

	@Override public void localBack() {
		if (detail == null) return;
		focusAfter = "bb-row-" + detail;
		detail = null;
		schedule();
		retireCheck();
		render();
		onBackChanged.run();
	}

	@Override public void setLocalBackListener(Runnable onChange) { onBackChanged = onChange == null ? () -> { } : onChange; }

	private void render() {
		refresh.stop();
		removeAll();
		BountiesModel.Result open = detail == null ? null : model.result(detail);
		if (open != null) renderDetail(open);
		else renderBoard();
		revalidate();
		repaint();
		if (focusAfter != null) {
			String f = focusAfter;
			focusAfter = null;
			SwingUtilities.invokeLater(() -> {
				JComponent c = find(this, f);
				if (c != null) c.requestFocusInWindow();
			});
		}
	}

	private void renderBoard() {
		if (context.snapshot().scope().live()) { liveBoard(); return; }
		Card head = new Card(uiContext, "Encounter bounties");
		head.setName("bb-heading");
		head.addAll(text("bb-account", FontRole.SMALL, Tone.MUTED, model.accountLine));
		add(head);
		add(search);
		List<String> options = new ArrayList<>();
		options.add("all");
		for (BountiesModel.Readiness r : BountiesModel.SECTIONS) options.add(r.name());
		RDropdown<String> f = new RDropdown<>(uiContext, "Readiness", options, k -> k.equals("all") ? "All statuses" : BountiesModel.Readiness.valueOf(k).label, k -> {
			filter = k.equals("all") ? null : BountiesModel.Readiness.valueOf(k);
			focusAfter = "bb-filter";
			render();
		});
		f.setName("bb-filter");
		f.restore(filter == null ? "all" : filter.name());
		add(f);
		List<BountiesModel.Result> matches = model.matches(filter, query);
		if (matches.isEmpty()) {
			add(text("bb-empty", FontRole.SMALL, Tone.TEXT, "No bounties match these filters."));
			return;
		}
		for (BountiesModel.Readiness section : BountiesModel.SECTIONS) {
			StackPanel body = new StackPanel(3);
			body.setOpaque(false);
			int n = 0;
			for (BountiesModel.Result r : matches) {
				if (r.readiness != section) continue;
				n++;
				RButton b = button("bb-row-" + r.entry.key, r.entry.name + "  ›", () -> openDetail(r.entry.key));
				b.getAccessibleContext().setAccessibleName(r.entry.name + ", " + section.label);
				body.add(b);
			}
			if (n == 0) continue;
			Expandable e = new Expandable(uiContext, section.label + " · " + n, body);
			e.setName("bb-group-" + section.name());
			e.setExpanded(!closed.contains(section));
			e.addExpansionListener(x -> { if (x) closed.remove(section); else closed.add(section); });
			add(e);
		}
	}

	private void renderDetail(BountiesModel.Result r) {
		BountiesData.Entry e = r.entry;
		Card c = new Card(uiContext, e.name);
		c.setName("bb-detail");
		boolean live = context.snapshot().scope().live();
		if (live) {
			c.addAll(text("bb-state", FontRole.BODY, Tone.ACCENT, label(r.readiness)),
				text("bb-reason", FontRole.BODY, Tone.TEXT, explanation(r)));
			if (r.readiness == BountiesModel.Readiness.REACH && !checked.get(e.key).shortages.isEmpty())
				c.addAll(button("bb-stock", "Check Bank Memory", () -> context.navigate(RouteId.BANK)));
			if (winners.containsKey(e.key)) c.addAll(button("bb-setup", "Best in Bank · " + String.join(" + ", winners.get(e.key)), () -> openPlan(e)));
		} else c.addAll(text("bb-state", FontRole.BODY, Tone.ACCENT, r.readiness.label), text("bb-reason", FontRole.SMALL, Tone.TEXT, r.reason));
		if (live && eligible(r)) {
			List<List<String>> choices = methods(e);
			if (choices.isEmpty()) c.addAll(text("bb-planner-note", FontRole.SMALL, Tone.MUTED,
				"No encounter-specific Outfitter check is available yet."));
			else {
				List<String> options = new ArrayList<>();
				for (List<String> choice : choices) options.add(String.join(" + ", choice));
				// The encounter's archived style first (Outfitter's default), not simply the first style listed.
				if (!options.contains(chosenStyle)) chosenStyle = options.contains(e.defaultStyle) ? e.defaultStyle : options.get(0);
				RDropdown<String> method = new RDropdown<>(uiContext, "Combat style", options, value -> value, value -> chosenStyle = value);
				method.setName("bb-method");
				method.restore(chosenStyle);
				RButton check = button("bb-check", checking == null ? "Check readiness" : "Checking…",
					() -> checkReadiness(e, choices.get(options.indexOf(chosenStyle))));
				check.setEnabled(checking == null);
				c.addAll(method, check);
				if (checkingNote != null) c.addAll(text("bb-check-note", FontRole.SMALL, Tone.MUTED, checkingNote));
			}
		}
		if (!live) {
			StackPanel ref = new StackPanel(3);
			ref.setOpaque(false);
			ref.add(text("bb-ref-gear", FontRole.SMALL, Tone.TEXT, e.gear));
			ref.add(text("bb-ref-status", FontRole.SMALL, Tone.MUTED, "Reference status: " + e.referenceStatus));
			ref.add(text("bb-ref-access", FontRole.SMALL, Tone.MUTED, "Detailed access requirements unavailable."));
			Expandable x = new Expandable(uiContext, "Archived preparation reference", ref);
			x.setName("bb-reference");
			x.setExpanded(false);
			c.addAll(x);
		}
		add(c);
		// ENCOUNTER ids are the archived encounter keys Lane B's Chronicle and Outfitter resolve (B/outfitter.json, frozen aliases).
		if (e.outfitKey != null) {
			String encounter = e.outfitKey;
			add(button("bb-chronicle", "Open Boss Chronicle", () -> context.navigate(RouteId.CHRONICLE, RouteRequest.Param.ENCOUNTER, encounter)));
			if (!live || !winners.containsKey(e.key)) add(button("bb-outfit", "Open Outfitter", () -> context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER, encounter)));
		}
		if (r.readiness == BountiesModel.Readiness.LOCKED && e.gate != null)
			add(button("bb-access", "View unmet requirement", () -> context.navigate(RouteId.PATHFINDER, RouteRequest.Param.MILESTONE, PathfinderData.slug(e.gate))));
	}

	private void openDetail(String key) {
		retireCheck();
		chosenStyle = winners.containsKey(key) ? String.join(" + ", winners.get(key)) : null;
		detail = key;
		render();
		onBackChanged.run();
		// Owner live audit 2026-12-12: run the same Outfitter check for the default style on opening, so the board never
		// says no check exists while Outfitter holds a result (its planner cache answers immediately when it does).
		BountiesModel.Result r = model.result(key);
		if (r != null && r.readiness == BountiesModel.Readiness.UNKNOWN && !checked.containsKey(key) && chosenStyle != null) {
			List<List<String>> choices = methods(r.entry);
			for (List<String> choice : choices)
				if (String.join(" + ", choice).equals(chosenStyle)) { checkReadiness(r.entry, choice); break; }
		}
	}

	private TextBlock text(String name, FontRole role, Tone tone, String t) {
		TextBlock b = new TextBlock(uiContext, t, role, tone);
		b.setName(name);
		return b;
	}

	private RButton button(String name, String label, Runnable run) {
		RButton b = new RButton(uiContext, label);
		b.setName(name);
		b.addActionListener(ev -> run.run());
		return b;
	}

	static JComponent find(java.awt.Component c, String name) {
		if (name.equals(c.getName()) && c instanceof JComponent) return (JComponent) c;
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) {
			JComponent j = find(k, name);
			if (j != null) return j;
		}
		return null;
	}
}
