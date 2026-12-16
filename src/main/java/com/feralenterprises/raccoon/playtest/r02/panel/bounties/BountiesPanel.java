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
	private final Runnable stopGoals;
	private Set<String> goalFights = Set.of();
	private final Set<BountiesModel.Readiness> closed = new HashSet<>();
	private BountiesModel model;
	private final Map<String, CombatAdvisor.Plan> checked = new HashMap<>();
	private List<Object> evidence;
	private FixtureSnapshot captured, progress;
	private List<Object> progressKey;
	private final Map<String,BountyAdvice> advice = new java.util.LinkedHashMap<>();
	private final Map<String,CombatAdvisor.Fit> fits = new HashMap<>();
	private List<Object> lastAssignment;
	private final Set<String> revoked = new HashSet<>();
	private final Map<String, String> taskGates = new HashMap<>();
	private CombatAdvisor planner;
	private boolean ownsPlanner, stale;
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
			if (captured.scope().live()) { updateRows(); return; }
			focusAfter = "bb-search";
			render();
		});
		search.setName("bb-search");
		timeout.setRepeats(false);
		scan.setRepeats(false);
		refresh.setRepeats(false);
		addHierarchyListener(event -> {
			if (disposed || (event.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0) return;
			if (isShowing()) render();
			else schedule();
		});
		capture(context.snapshot());
		stopGoals = context.objectives().onChange(() -> {
			if (!disposed && isShowing() && detail == null) changed();
		});
		context.onSnapshot(this::onSnapshot);
		uiContext.addChangeListener(textScaleChanged);
	}

	@Override public void dispose() {
		disposed = true;
		stopGoals.run();
		closePlanner();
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
		if (detail != null && isShowing()) render();
		else if (isShowing() && !refresh.isRunning()) refresh.start();
	}

	void updateRows() {
		if (disposed || detail != null || !captured.scope().live()) return;
		rows.removeAll();
		populateRows();
		rows.revalidate();
		rows.repaint();
	}

	private String boss(BountiesData.Entry e) {
		return context.registry().encounter(e.outfitKey).map(d -> d.name()).orElse(e.name);
	}

	private boolean wild(BountiesData.Entry e) {
		return WildernessSafety.boss(captured, e.outfitKey, e.category).wilderness();
	}

	/**
	 * BNT-002: the same gate as Outfitter's Best in Bank. A Wilderness boss is evaluated once the player's opt-in and
	 * this account's death evidence lift it; until then it stays a risk entry, never a readiness verdict.
	 */
	private boolean wildBlocked(BountiesData.Entry e) {
		return wild(e) && WildernessSafety.boss(captured, e.outfitKey, e.category).ownedPlanning
			!= WildernessSafety.OwnedPlanning.STANDARD_RULES;
	}

	private boolean eligible(BountiesModel.Result r) {
		return !BountiesModel.ultimate(captured) && !taskGates.containsKey(r.entry.key) && !wildBlocked(r.entry) && r.readiness != BountiesModel.Readiness.LOCKED
			&& !needsBank();
	}


	private boolean needsBank() {
		ContainerState state = captured.container(Container.BANK).state();
		return !BountiesModel.ultimate(captured) && (state == ContainerState.INCOMPLETE || state == ContainerState.UNAVAILABLE);
	}

	private void schedule() {
		if (!disposed && (detail == null || !isShowing()) && usable(captured)) scan.restart();
	}

	// The launch scan continues across route changes. Only repaint rows while visible.
	void scanNext() {
		if (disposed || (detail != null && isShowing()) || checking != null || !usable(captured)) return;
		// Give each encounter a first pass before revisiting alternate styles.
		BountiesModel.Result next = null;
		int fewest = Integer.MAX_VALUE;
		for (BountiesModel.Result r : model.matches(null, "")) {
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

	/** Near-optimal and close gear first within a readiness group; sufficient next; unknown or short last. */
	static int fitRank(CombatAdvisor.Fit fit) {
		if (fit == CombatAdvisor.Fit.NEAR_OPTIMAL || fit == CombatAdvisor.Fit.CLOSE || fit == CombatAdvisor.Fit.ABOVE) return 0;
		return fit == CombatAdvisor.Fit.SUFFICIENT ? 1 : 2;
	}

	private static int priority(BountiesData.Entry e, CombatAdvisor.Plan p, CombatAdvisor.Fit fit) {
		if (p == null) return 0;
		if (p.verifiedReady() || p.provisionalReady()) {
			int score = (fit == CombatAdvisor.Fit.BELOW || fit == CombatAdvisor.Fit.LOW_DEFENCE) ? 40 : fit == CombatAdvisor.Fit.UNKNOWN ? 50 : 60;
			return score + (p.verifiedReady() ? 5 : 0);
		}
		if (BountiesModel.liveStatus(e,p).readiness == BountiesModel.Readiness.REACH) return 30;
		if (!p.shortages.isEmpty() && p.blockers.isEmpty() && p.readiness.isEmpty()) return 25;
		return p.status == CombatAdvisor.Plan.Status.NOT_VIABLE ? 1 : 10;
	}

	private void openPlan(BountiesData.Entry e) {
		List<String> style = winners.get(e.key);
		if (style != null) context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER,
			e.outfitKey + ":bank:" + String.join(",", style));
	}

	private String explanation(BountiesModel.Result r) {
		BountiesData.Entry e = r.entry;
		if (r.readiness == BountiesModel.Readiness.TASK || r.readiness == BountiesModel.Readiness.LOCKED
				|| r.readiness == BountiesModel.Readiness.FIT || r.readiness == BountiesModel.Readiness.EXPERIENCED || r.readiness == BountiesModel.Readiness.PREPARE
				|| r.readiness == BountiesModel.Readiness.BELOW || r.readiness == BountiesModel.Readiness.OUTGROWN
				|| r.readiness == BountiesModel.Readiness.UNKNOWN && !r.reason.startsWith("Waiting")) return r.reason;
		if (wildBlocked(e)) return "Wilderness • Turn on Wilderness Best in Bank in Settings to evaluate.";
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
			case LOCKED: return "Access needed";
			case OUTGROWN: return "Above tier";
			default: return state.label;
		}
	}

	private String selected;
	private boolean allFights, evidenceOpen;
	private final Set<BountiesModel.Readiness> searchClosed = new HashSet<>();

	private boolean unsupported(BountiesModel.Result r) {
		return r.readiness == BountiesModel.Readiness.UNKNOWN && (wildBlocked(r.entry) || methods(r.entry).isEmpty());
	}

	private BountyTicket ticket(BountiesModel.Result r, boolean featured) {
		BountiesData.Entry e = r.entry;
		boolean ready = r.readiness == BountiesModel.Readiness.READY || r.readiness == BountiesModel.Readiness.EXPERIENCED
			&& verifiedPlan(e.key);
		int tier = BossingLadder.position(e.outfitKey).tier;
		String tag = tier == 0 ? "" : " · " + BossingLadder.label(tier);
		String action = ready ? "Open Best in Bank" : wildBlocked(e) ? "Wilderness risk"
			: unsupported(r) ? "Boss Chronicle" : "View checks";
		String hint = unsupported(r) ? (wildBlocked(e) ? "Wilderness rules" : "No supported setup") : explanation(r);
		if (r.readiness == BountiesModel.Readiness.PENDING)
			hint = e.key.equals(checking) ? "Checking setup…" : checked.containsKey(e.key) ? "Trying other styles…" : "Queued";
		else if (ready && featured) hint = "Ready with " + hint;
		else if (ready && fits.get(e.key) != null && BountyAdvice.adequate(fits.get(e.key)))
			hint += " · " + BountyAdvice.gearLabel(fits.get(e.key));
		else if (r.readiness == BountiesModel.Readiness.FIT) {
			hint = String.join(" + ", winners.get(e.key)) + " · " + r.reason;
		}
		else if (checked.containsKey(e.key) && (r.readiness == BountiesModel.Readiness.SETUP
				|| r.readiness == BountiesModel.Readiness.UNKNOWN && !hint.startsWith("Quest") && !hint.startsWith("Check ") && !hint.startsWith("Need "))) {
			hint = BountiesModel.hint(hint, checked.get(e.key));
		}
		if (ready && goalFights.contains("boss:" + e.outfitKey)) hint = "Goal match · " + hint;
		String kc = advice.get(e.key).history(progress);
		if (!kc.isEmpty() && r.readiness != BountiesModel.Readiness.PENDING) hint = kc + " · " + hint;
		List<String> styles = winners.getOrDefault(e.key,List.of());
		java.awt.image.BufferedImage icon = ready && styles.size()==1
			? com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.styleIcon(context.assets(),styles.get(0)) : null;
		BountyTicket row = new BountyTicket(uiContext, context.assets().portrait(e.outfitKey), icon, featured,
			new java.awt.Color(ready || r.readiness == BountiesModel.Readiness.FIT ? 0xb6dc92 : r.readiness == BountiesModel.Readiness.REACH ? 0xf2cd82 : 0xd5ccbd),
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
			else if (wildBlocked(e)) context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER, e.outfitKey + ":risk");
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
		FixtureSnapshot snapshot = captured;
		String bank = BountiesModel.ultimate(snapshot) ? "Ultimate Ironman" : needsBank() ? "Scan bank" : snapshot.bankCurrent() || snapshot.container(Container.BANK).state() == ContainerState.CURRENT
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
			options.add(state.name());
		for (var state : List.of(BountiesModel.Readiness.FIT, BountiesModel.Readiness.EXPERIENCED, BountiesModel.Readiness.PREPARE, BountiesModel.Readiness.BELOW)) options.add(state.name());
		options.add(BountiesModel.Readiness.SETUP.name());
		options.add(BountiesModel.Readiness.TASK.name());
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
		add(refreshButton());
		add(new BountyFilters(search, f));
		add(rows);
		updateRows();
	}

	private boolean pending(BountiesModel.Result r) {
		if (r.readiness == BountiesModel.Readiness.EXPERIENCED && verifiedPlan(r.entry.key)) return false;
		return usable(captured) && (r.readiness != BountiesModel.Readiness.READY && r.readiness != BountiesModel.Readiness.OUTGROWN) && eligible(r)
			&& !attempted.getOrDefault(r.entry.key, Set.of()).containsAll(methods(r.entry));
	}

	private int boardRank(BountiesModel.Result r) {
		int rank;
		switch (r.readiness) {
			case READY: rank = 0; break;
			case EXPERIENCED:
				rank = checked.containsKey(r.entry.key) && checked.get(r.entry.key).verifiedReady() ? 0 : 1;
				break;
			case FIT: rank = 1; break;
			case REACH: rank = 2; break;
			case PREPARE: rank = 4; break;
			case PENDING: rank = 5; break;
			default: rank = 6;
		}
		return rank * 10 + (advice.get(r.entry.key).beaten(progress) ? 2 : 0)
			+ (fitRank(fits.get(r.entry.key)));
	}

	private boolean verifiedPlan(String key) {
		CombatAdvisor.Plan plan = checked.get(key);
		return plan != null && plan.verifiedReady();
	}

	private Set<String> activeBossGoals() {
		var board = context.objectives().board();
		if (!captured.scope().signedIn() || !captured.scope().account().equals(board.account)) return Set.of();
		return board.personalGoals().stream()
			.filter(goal -> goal.state == com.feralenterprises.raccoon.playtest.r02.objective.Objective.State.ACTIVE
				&& goal.metric == com.feralenterprises.raccoon.playtest.r02.objective.PersonalGoal.Metric.BOSS_KILLS)
			.flatMap(goal -> goal.activities.stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
	}

	private boolean verifiedGoalMatch(BountiesModel.Result result) {
		return verifiedPlan(result.entry.key) && goalFights.contains("boss:" + result.entry.outfitKey)
			&& (result.readiness == BountiesModel.Readiness.READY || result.readiness == BountiesModel.Readiness.EXPERIENCED);
	}

	private void populateRows() {
		List<BountiesModel.Result> visible = new ArrayList<>();
		int remaining = 0;
		for (BountiesModel.Result r : model.matches(null, query)) {
			if (r.readiness == BountiesModel.Readiness.TASK && !allFights && query.isBlank()
					&& filter != BountiesModel.Readiness.TASK) continue;
			if (pending(r)) {
				remaining++;
				if (filter == null) visible.add(new BountiesModel.Result(r.entry, BountiesModel.Readiness.PENDING, ""));
			} else if ((filter == null || filter == r.readiness)
					&& (!unsupported(r) || allFights || !query.isBlank() && filter == null)) visible.add(r);
		}
		if (BountiesModel.ultimate(captured)) rows.add(text("bb-scan", FontRole.SMALL, Tone.MUTED,
            "Ultimate Ironman · Bank-based gear and supply checks are unavailable."));
        else if (!needsBank() && !usable(captured)) rows.add(text("bb-scan", FontRole.SMALL, Tone.MUTED, "Waiting for world data…"));
		else if (needsBank()) rows.add(text("bb-scan", FontRole.BODY, Tone.ACCENT, "Open your bank to check gear and supplies."));
		else if (remaining != 0) {
			BountiesModel.Result active = checking == null ? null : model.result(checking);
			String message = active == null ? "Checking setups" : "Checking " + active.entry.name;
			rows.add(text("bb-scan", FontRole.SMALL, Tone.MUTED, message + "  ·  " + remaining + " left"));
		}
		goalFights = activeBossGoals();
		visible.sort(java.util.Comparator.comparingInt((BountiesModel.Result r) -> boardRank(r) / 10)
			.thenComparing(r -> !verifiedGoalMatch(r))
			.thenComparingInt(this::boardRank));
		boolean board = !allFights && filter == null && query.isBlank();
		if (board) {
			int total = visible.size();
			visible.removeIf(r -> boardRank(r) >= 40 && r.readiness != BountiesModel.Readiness.PENDING);
			int listed = 0;
			for (var it = visible.iterator(); it.hasNext();) {
				var r = it.next();
				if (r.readiness != BountiesModel.Readiness.PENDING && ++listed > 5) it.remove();
			}
			if (total > visible.size()) rows.add(text("bb-more", FontRole.SMALL, Tone.MUTED,
				"Best matches · All fights for the full list"));
		}
		if (visible.isEmpty() && remaining == 0 && !needsBank() && !BountiesModel.ultimate(captured)) {
			rows.add(text("bb-empty", FontRole.SMALL, Tone.TEXT, board
				? "No close matches. Open All fights to see gear gaps and access requirements." : "No matching fights."));
		}
		BountiesModel.Result pick = null;
		for (BountiesModel.Result r : visible) {
			if (r.entry.key.equals(selected)) { pick = r; break; }
		}
		boolean chosen = pick != null;
		if (!chosen && board) pick = visible.stream()
			.filter(r -> r.readiness == BountiesModel.Readiness.READY
				|| r.readiness == BountiesModel.Readiness.EXPERIENCED && verifiedPlan(r.entry.key))
			.findFirst().orElse(null);
		if (pick != null) {
			rows.add(ticket(pick, true));
			if (chosen) rows.add(button("bb-unselect", "Back to list", () -> { selected = null; updateRows(); }));
		}
		for (BountiesModel.Readiness state : List.of(BountiesModel.Readiness.READY, BountiesModel.Readiness.FIT, BountiesModel.Readiness.EXPERIENCED, BountiesModel.Readiness.REACH,
				BountiesModel.Readiness.PREPARE, BountiesModel.Readiness.BELOW, BountiesModel.Readiness.OUTGROWN, BountiesModel.Readiness.SETUP, BountiesModel.Readiness.PENDING, BountiesModel.Readiness.UNKNOWN, BountiesModel.Readiness.TASK, BountiesModel.Readiness.NOT_READY, BountiesModel.Readiness.LOCKED,
				BountiesModel.Readiness.UNSUPPORTED)) {
			List<BountiesModel.Result> group = new ArrayList<>();
			for (BountiesModel.Result r : visible)
				if ((unsupported(r) ? BountiesModel.Readiness.UNSUPPORTED : r.readiness) == state) group.add(r);
			if (group.isEmpty() || group.size()==1 && group.get(0)==pick) continue;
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
				for (BountiesModel.Result r : group) if (r != pick) list.add(ticket(r,false));
				rows.add(list);
			}
		}
	}

	private static boolean usable(FixtureSnapshot s) {
		ContainerState bank = s.container(Container.BANK).state();
		return s.scope().live() && !BountiesModel.ultimate(s) && s.membersWorld().status() == EvidenceStatus.VERIFIED
			&& (bank == ContainerState.CURRENT || bank == ContainerState.HISTORICAL);
	}

	private RButton refreshButton() {
		return button("bb-refresh", stale ? "Your account changed · Update" : "Refresh bounties", () -> {
			if (disposed) return;
			localBack();
			capture(context.snapshot());
		});
	}

	private void closePlanner() {
		if (ownsPlanner) planner.close();
		planner = null;
		ownsPlanner = false;
	}

	private void capture(FixtureSnapshot s) {
		scan.stop();
		retireCheck();
		closePlanner();
		captured = s;
		evidence = CombatEvidence.key(s);
		stale = false;
		profiles.clear();
		checked.clear();
		fits.clear();
		advice.clear();
		if (data.live.size() > 8) closed.add(BountiesModel.Readiness.PENDING);
		if (s.scope().live()) for (var e : data.live)
			advice.put(e.key, new BountyAdvice(e, context.registry(), context.combatAdvisor(), boss(e)));
		progress = s;
		progressKey = progressKey(s);
		winners.clear();
		attempted.clear();
		selected = null;
		revoked.clear();
		updateTaskGates(s);
		rebuildModel();
		render();
		schedule();
	}

	// A finished or replaced task can revoke eligibility immediately. A new task cannot grant
	// readiness from a previous scan. It must be captured by the owner's manual refresh.
	private void updateTaskGates(FixtureSnapshot current) {
		lastAssignment = CombatEvidence.assignment(current);
		taskGates.clear();
		if (!current.scope().live()) return;
		CombatAdvisor advisor = context.combatAdvisor();
		for (BountiesData.Entry e : data.live) {
			String gate = advisor.slayerGate(current, boss(e));
			if (gate != null) revoked.add(e.key);
			else if (revoked.contains(e.key)) gate = "New task · Refresh";
			if (gate != null) taskGates.put(e.key, gate);
		}
	}

	private List<Object> progressKey(FixtureSnapshot s) {
		List<Object> key = new ArrayList<>();
		for (var rules : advice.values()) rules.progress(s, key);
		return key;
	}

	private void rebuildModel() {
		model = BountiesModel.of(captured, data, checked);
		if (!captured.scope().live()) return;
		model.results.replaceAll(r -> BountiesModel.membersOnlyOnFreeWorld(captured, r.entry) || BountiesModel.ultimate(captured) ? r
            : taskGates.containsKey(r.entry.key)
			? new BountiesModel.Result(r.entry, BountiesModel.Readiness.TASK, taskGates.get(r.entry.key))
			: advice.get(r.entry.key).assess(progress, r, checked.get(r.entry.key),
				fits.getOrDefault(r.entry.key, CombatAdvisor.Fit.UNKNOWN)));
	}

	private boolean sameSession(FixtureSnapshot s) {
		return captured.generation() == s.generation() && captured.scope().equals(s.scope());
	}

	private void onSnapshot(FixtureSnapshot s) {
		if (disposed) return;
		if (!sameSession(s)) {
			detail = selected = chosenStyle = null;
			capture(s);
			return;
		}
        if (BountiesModel.ultimate(captured) != BountiesModel.ultimate(s)) {
            capture(s);
            return;
        }
        // Keep listening through login until both world access and a usable bank are available.
		// After that, changing stock only marks the board. Never invalidate an in-flight pass.
		if (usable(captured) && !lastAssignment.equals(CombatEvidence.assignment(s))) {
			updateTaskGates(s);
			stale = true;
			if (checking != null && taskGates.containsKey(checking)) {
				retireCheck();
				schedule();
			}
			rebuildModel();
			render();
		}
		if (usable(captured)) {
			List<Object> next = progressKey(s);
			if (!next.equals(progressKey)) {
				progressKey = next;
				progress = s;
				rebuildModel();
				if (isShowing() || detail != null) render();
			}
		}
		if (stale) return;
		List<Object> current = CombatEvidence.key(s);
		if (current.equals(evidence)) return;
		// Reading the quest log or updating KC must not turn an unchanged bag into stale stock.
		if (usable(captured) && captured.container(Container.BANK).items().equals(s.container(Container.BANK).items())
				&& captured.container(Container.BANK).state() == s.container(Container.BANK).state()
				&& captured.bankCurrent() == s.bankCurrent()
				&& captured.container(Container.EQUIPMENT).items().equals(s.container(Container.EQUIPMENT).items())
				&& captured.container(Container.INVENTORY).items().equals(s.container(Container.INVENTORY).items())
				&& CombatEvidence.levels(captured).equals(CombatEvidence.levels(s))
				&& captured.spellbook().status() == s.spellbook().status()
				&& java.util.Objects.equals(captured.spellbook().hasValue() ? captured.spellbook().value() : null,
					s.spellbook().hasValue() ? s.spellbook().value() : null)
				&& captured.runePouch().equals(s.runePouch())
				&& captured.membersWorld().status() == s.membersWorld().status()
				&& java.util.Objects.equals(
                    captured.membersWorld().hasValue() ? captured.membersWorld().value() : null,
                    s.membersWorld().hasValue() ? s.membersWorld().value() : null)) {
			evidence = current;
			return;
		}
		if (!usable(captured)) {
			capture(s);
			return;
		}
		// The list updates on its own; while a bounty is open it waits for the player to come back to the list.
		if (detail == null) {
			capture(s);
			return;
		}
		stale = true;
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

	static boolean allowed(String key, List<String> styles) {
		switch (key) {
			case "dagannoth-kings": return styles.containsAll(List.of("melee","ranged","magic"));
			case "demonic-gorillas": case "tormented-demons": return new HashSet<>(styles).size() >= 2;
			case "vorkath": return !styles.equals(List.of("magic"));
			default: return true;
		}
	}

	private List<List<String>> supportedMethods(BountiesData.Entry entry) {
		// Do not attribute a combined Kings setup to an individual King without an exact supported profile.
		CombatAdvisor advisor = context.combatAdvisor();
		List<List<String>> choices = new ArrayList<>();
		for (String style : List.of("melee", "ranged", "magic"))
			if (allowed(entry.outfitKey, List.of(style)) && advisor.supports(boss(entry), style)) choices.add(List.of(style));
		for (var hybrid : advisor.switchStyleCombinations(boss(entry))) if (allowed(entry.outfitKey, hybrid)) choices.add(hybrid);
		choices.sort(java.util.Comparator.comparing(choice -> !String.join(" + ", choice).equals(entry.defaultStyle)));
		return choices;
	}

	private void resumeObjective() {
		if (!objectivesPoll.isRunning() || checking == null || disposed) return;
		FixtureSnapshot now = context.snapshot();
		BountiesModel.Result r = model.result(checking);
		if (r == null || !sameSession(now)) return;
		if (context.combatAdvisor().objective(now.scope().account(), boss(r.entry)) == null) return;
		List<String> styles = inFlight;
		retireCheck();
		checkReadiness(r.entry, styles);
	}

	private void checkReadiness(BountiesData.Entry entry, List<String> styles) {
		FixtureSnapshot snapshot = captured;
		CombatAdvisor advisor = context.combatAdvisor();
		if (checking != null || !snapshot.scope().live() || !methods(entry).contains(styles)) return;
		BountiesModel.Result current = model.result(entry.key);
		if (current == null || !eligible(current)) return;
		if (disposed || !sameSession(context.snapshot()) || !usable(snapshot)) return;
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
		if (planner == null) {
			planner = advisor.bountyPlanner();
			ownsPlanner = planner != advisor;
		}
		planner.bestInBank(snapshot, name, styles, mode, plan -> {
			FixtureSnapshot now = context.snapshot();
			if (token != request || !entry.key.equals(checking) || !sameSession(now)) return;
			retireCheck();
			attempted.computeIfAbsent(entry.key, k -> new HashSet<>()).add(styles);
			schedule();
			if (plan != null) {
				CombatAdvisor.Plan old = checked.get(entry.key);
				var fit = advisor.bountyFit(name, plan, styles.get(0));
				if (styles.equals(winners.get(entry.key)) || priority(entry, plan, fit) > priority(entry, old, fits.get(entry.key))) {
					fits.put(entry.key, fit);
					checked.put(entry.key, plan);
					winners.put(entry.key, styles);
				}
				rebuildModel();
				checkingNote = entry.key.equals(detail) ? plan.headline : null;
			}
			changed();
		});
	}

	@Override public boolean hasLocalBack() { return detail != null; }

	@Override public void localBack() {
		if (detail == null) return;
		focusAfter = "bb-row-" + detail;
		detail = selected = null;
		onBackChanged.run();
		if (stale && !disposed) {
			capture(context.snapshot());
			return;
		}
		schedule();
		render();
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
		if (captured.scope().live()) { liveBoard(); return; }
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
		boolean live = captured.scope().live();
		if (live) {
			c.addAll(text("bb-state", FontRole.BODY, Tone.ACCENT, label(r.readiness)),
				text("bb-reason", FontRole.BODY, Tone.TEXT, explanation(r)));
			var facts = advice.get(e.key);
			String history = facts.history(progress);
			if (!history.isEmpty()) c.addAll(text("bb-history", FontRole.SMALL, Tone.ACCENT, history));
            if (e.outfitKey != null) {
                var drops = com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions.progress(context, e.outfitKey);
                long missing = drops.stream().filter(drop -> drop.log.status() == EvidenceStatus.VERIFIED
                    && !drop.log.value()).count();
                if (missing > 0) c.addAll(text("bb-unique-progress", FontRole.SMALL, Tone.MUTED,
                    missing + " notable drops still missing from the verified Collection Log"));
            }
			for (String q : facts.quests) {
				var state = progress.quest(q);
				String value = state.hasValue() ? state.value().name().toLowerCase(java.util.Locale.ROOT).replace('_',' ') : "unobserved";
				if (state.status() == EvidenceStatus.STALE) value += " (saved)";
				c.addAll(text("bb-quest-"+q, FontRole.SMALL, Tone.TEXT, q+" · "+value));
			}
			if (checked.containsKey(e.key) && eligible(r)) {
				var plan = checked.get(e.key);
				String fit = fits.get(e.key).name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
				c.addAll(text("bb-fit", FontRole.SMALL, Tone.ACCENT, "Wiki gear · "+fit+" · "+plan.method));
				if (e.outfitKey.equals("giant-mole") && r.reason.equals("Run potion optional")) {
					boolean stamina = List.of(12625,12627,12629,12631).stream()
						.anyMatch(id -> captured.container(Container.BANK).items().getOrDefault(id,0L) > 0);
					c.addAll(text("bb-run", FontRole.SMALL, Tone.TEXT, stamina ? "Stamina available in bank" : "Run restoration is optional"));
				} else if (!plan.shortages.isEmpty()) c.addAll(text("bb-trip", FontRole.SMALL, Tone.TEXT,
					"Trip supplies · "+String.join(" · ",plan.shortages)));
				for (String note : plan.checks) {
					if (note.startsWith("Engine-only gear")) { c.addAll(text("bb-gear-only", FontRole.SMALL, Tone.TEXT, "No supply list for this method.")); continue; }
					if (note.startsWith("Balanced: ") || note.startsWith("Defensive: ")) continue;
					if (note.startsWith("Encounter access unobserved:") && (facts.beaten(progress)
							|| facts.quests.stream().anyMatch(q -> note.contains(q) && progress.verifiedQuest(q)==QuestState.COMPLETE))) continue;
					if (note.contains("confirm unlock") && facts.beaten(progress)) continue;
					String line = note.contains("God Wars route") ? "Entry · Check follower count or ecumenical key." : note;
					c.addAll(text("bb-trip-check", FontRole.SMALL, Tone.TEXT, line));
				}
			}
			if (r.readiness == BountiesModel.Readiness.REACH && checked.containsKey(e.key) && !checked.get(e.key).shortages.isEmpty())
				c.addAll(button("bb-stock", "Check Bank Memory", () -> context.navigate(RouteId.BANK)));
			if (eligible(r) && winners.containsKey(e.key)) c.addAll(button("bb-setup", "Best in Bank · " + String.join(" + ", winners.get(e.key)), () -> openPlan(e)));
		} else c.addAll(text("bb-state", FontRole.BODY, Tone.ACCENT, r.readiness.label), text("bb-reason", FontRole.SMALL, Tone.TEXT, r.reason));
		if (live && stale) c.addAll(refreshButton());
		else if (live && usable(captured) && eligible(r)) {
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
			if (!live || (r.readiness != BountiesModel.Readiness.TASK && !winners.containsKey(e.key))) add(button("bb-outfit", "Open Outfitter", () -> context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER, live ? encounter + ":bank" : encounter)));
		}
		if (r.readiness == BountiesModel.Readiness.LOCKED && e.gate != null && r.reason.contains(e.gate))
			add(button("bb-access", "View unmet requirement", () -> context.navigate(RouteId.PATHFINDER, RouteRequest.Param.MILESTONE, PathfinderData.slug(e.gate))));
	}

	private void openDetail(String key) {
		checkingNote = null;
		chosenStyle = winners.containsKey(key) ? String.join(" + ", winners.get(key)) : null;
		detail = key;
		render();
		onBackChanged.run();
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
