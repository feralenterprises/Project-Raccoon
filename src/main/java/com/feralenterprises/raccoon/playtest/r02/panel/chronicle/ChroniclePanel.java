package com.feralenterprises.raccoon.playtest.r02.panel.chronicle;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Encounter;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog.Reward;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.WildernessWarnings;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.WildernessSafety;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.SegmentedSelector;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.shell.RouteAware;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import static com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.*;

final class ChroniclePanel extends StackPanel implements LocalBack, RouteAware, com.feralenterprises.raccoon.ui.lifecycle.Disposable {
	private javax.swing.JDialog manualEditor;
	private javax.swing.SwingWorker<List<String>, Void> oddsWorker;
	private static final List<String> STYLES = List.of("all", "melee", "ranged", "magic");
	private static final DateTimeFormatter UTC_DATE = DateTimeFormatter.ofPattern("dd MMM · HH:mm z", Locale.ROOT).withZone(java.time.ZoneId.systemDefault());
	private static final String KINGS = "dagannoth-kings";

	private enum Sort {
		EASY("Easy → Hard"), HARD("Hard → Easy"), AZ("Name A–Z"), ZA("Name Z–A"), APPROACHES("Approaches");
		final String label;
		Sort(String label) { this.label = label; }
	}

	private enum Category {
		ALL("All bosses", ""), REGULAR("Regular", "Regular"), WILD("Wilderness", "Wilderness"),
		MOONS("Moons of Peril", "Moons"), DEMI("Demi-bosses", "Demi");
		final String label, registry;
		Category(String label, String registry) { this.label = label; this.registry = registry; }
		boolean accepts(String category) { return this == ALL || (this == WILD ? category.startsWith(registry) : registry.equals(category)); }
	}

	private enum Tab { OVERVIEW, DROPS, TRIPS }

	private final RouteContext context;
	private final CombatCatalog catalog;
	private final UiContext ui;
	private final StackPanel index = new StackPanel(5);
	private final StackPanel details = new StackPanel(5);
	private final StackPanel totals = new StackPanel(3);
	private final StackPanel rows = new StackPanel(4);
	private final StackPanel detailBody = new StackPanel(5);
	private final SearchField search;
	private final Map<Encounter, IndexRow> indexRows = new LinkedHashMap<>();
	// Portrait and style derivatives are owned by this scoped page.
	private final Map<BufferedImage, Map<Dimension, Icon>> scaledArt = new IdentityHashMap<>();
	private int defeated = -1, atZero = -1, savedCounts = -1;
	private List<Object> detailEvidence;
	private Category category = Category.ALL;
	private Sort sort = Sort.EASY;
	private String approach = "all", query = "";
	private Encounter selected;
	/** The detail was opened by a typed ENCOUNTER: it is the sender's context, not a local Back level (frozen R02). */
	private boolean fromRoute;
	private Tab tab = Tab.OVERVIEW;
	private final Runnable stopActivity;
	private Point indexScroll;
	private Runnable onBackChanged = () -> { };

	ChroniclePanel(RouteContext context, CombatCatalog catalog) {
		super(5);
		this.context = context;
		this.catalog = catalog;
		ui = context.ui();
		setName("boss-chronicle");
		Card ledger = ledgerHeader();
		ledger.add(totals);
		search = new SearchField(ui, "Search bosses…", s -> { query = s; renderRows(); });
		search.setName("chronicle-search");
		search.getAccessibleContext().setAccessibleName("Search bosses");
		ledger.add(search);
		// CHR-002: one full-width row each, so labels such as "Easy → Hard" never wrap at sidebar width.
		JPanel selects = new JPanel(new GridLayout(2, 1, 0, 4));
		selects.setOpaque(false);
		RDropdown<Category> groups = new RDropdown<>(ui, "Boss category", List.of(Category.values()), v -> v.label, v -> {
			category = v;
			renderRows();
		});
		RDropdown<Sort> sorting = new RDropdown<>(ui, "Sort bosses", List.of(Sort.values()), v -> v.label, v -> {
			sort = v;
			renderRows();
		});
		groups.setName("chronicle-category");
		sorting.setName("chronicle-sort");
		selects.add(groups);
		selects.add(sorting);
		ledger.add(selects);
		SegmentedSelector styleFilter = new SegmentedSelector(ui, "All", "Melee", "Ranged", "Magic");
		styleFilter.setName("chronicle-approach");
		styleFilter.getAccessibleContext().setAccessibleName("Documented approaches");
		styleFilter.addSelectionListener(i -> { approach = STYLES.get(i); renderRows(); });
		ledger.add(styleFilter);
		index.add(ledger);
		index.add(rows);
		add(index);
		add(details);
		details.setVisible(false);
		context.onSnapshot(s -> {
			if (selected == null) refreshIndex();
			else refreshDetail();
		});
		stopActivity = context.activityFeed().onChange(() -> {
            if (selected != null && tab == Tab.DROPS) refreshDetail();
        });
        refreshIndex();
        renderRows();
    }

	private Card ledgerHeader() {
		BufferedImage wood = context.assets().art("PR-032");
		return new Card(ui, null) {
			@Override protected void paintComponent(Graphics g) {
				if (wood == null || !ChroniclePanel.this.ui.themed()) {
					super.paintComponent(g);
					return;
				}
				Graphics2D copy = Paints.prepare(g);
				cover(copy, wood, getWidth(), getHeight());
				copy.setColor(Paints.alpha(ChroniclePanel.this.ui.palette().panel, 190));
				copy.fillRect(2, 2, getWidth() - 4, getHeight() - 4);
				copy.dispose();
			}
		};
	}

	private String name(Encounter e) {
		return context.registry().encounter(e.key).map(EncounterDef::name).orElse(e.name);
	}

	private String group(Encounter e) {
		return context.registry().encounter(e.key).map(EncounterDef::category).orElse(e.category);
	}

	private Evidence<Integer> kc(Encounter e) {
		if (KINGS.equals(e.key)) return Evidence.unknown();
		EncounterDef definition = context.registry().encounter(e.key).orElse(null);
		String key = definition == null ? e.key : definition.kcKey();
		return key == null ? Evidence.notApplicable() : context.snapshot().officialKc(key);
	}

	private static boolean current(Evidence<?> evidence) {
		return evidence.status() == EvidenceStatus.VERIFIED || evidence.status() == EvidenceStatus.VERIFIED_ZERO;
	}

	private static String kcValue(Evidence<Integer> e) {
		if (e.status() == EvidenceStatus.NOT_APPLICABLE) return "Not applicable";
		if (!e.hasValue()) return e.status() == EvidenceStatus.UNAVAILABLE ? "Unavailable" : "Unknown";
		return quantity(e.value()) + (e.source() != null && e.source().startsWith("Official Hiscores") ? " · Hiscores" : "")
			+ (e.status() == EvidenceStatus.STALE ? " · saved observation" : "");
	}

	private Evidence<Integer> manualKc(Encounter encounter) {
		String key = context.registry().encounter(encounter.key).map(EncounterDef::kcKey).orElse(null);
		return key == null ? Evidence.unknown() : context.snapshot().manualKc(key);
	}

	private String kcLabel(Encounter encounter, Evidence<Integer> value, Evidence<Integer> manual) {
		if (KINGS.equals(encounter.key)) return "Individual KC · Rex, Prime, Supreme";
		if (!value.hasValue() && manual.hasValue()) return quantity(manual.value()) + " · manual";
		return value.hasValue() ? quantity(value.value()) + " KC" + (current(value) ? "" : " · saved")
			: "KC " + kcValue(value).toLowerCase(Locale.ROOT);
	}

	private String accessQuest(Encounter e) {
		if ("brutus".equals(e.key)) return "The Ides of Milk";
		if ("vorkath".equals(e.key)) return "Dragon Slayer II";
		return "";
	}

	private boolean locked(Encounter e) {
		String quest = accessQuest(e);
		Evidence<QuestState> evidence = context.snapshot().quest(quest);
		return !quest.isEmpty() && current(evidence) && evidence.value() != QuestState.COMPLETE;
	}

	private String access(Encounter e) {
		String quest = accessQuest(e);
		if (locked(e)) return "Locked · " + quest + " unmet";
		Evidence<QuestState> evidence = context.snapshot().quest(quest);
		if (!quest.isEmpty() && current(evidence)) return quest + " complete · other access unverified";
		return "Access unverified";
	}

	/**
	 * CHR-002: this account's current access, from the same quest and skill requirements Bounties uses, evaluated
	 * against live evidence. Archived access text is history, never a current requirement.
	 */
	private List<String> currentRequirements(Encounter e) {
		List<String> out = new java.util.ArrayList<>();
		String boss = name(e);
		var advisor = context.combatAdvisor();
		List<String> quests = new java.util.ArrayList<>(advisor.bountyQuests(boss));
		String gate = accessQuest(e);
		if (!gate.isEmpty() && !quests.contains(gate)) quests.add(gate);
		for (String quest : quests) {
			Evidence<QuestState> row = context.snapshot().quest(quest);
			String state = !row.hasValue() ? "not observed" : row.value() == QuestState.COMPLETE ? "complete"
				: row.value() == QuestState.IN_PROGRESS ? "in progress" : "not started";
			out.add(quest + " · " + state + (row.status() == EvidenceStatus.STALE ? " (saved)" : ""));
		}
		advisor.bountyLevels(boss).forEach((skill, level) -> {
			Evidence<Integer> row = context.snapshot().skill(skill.toLowerCase(Locale.ROOT)).level();
			String state = !row.hasValue() ? "level not observed" : row.value() >= level ? "met" : "you have " + row.value();
			out.add(skill + " " + level + " · " + state);
		});
		if (out.isEmpty()) out.add(advisor == com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.NONE
			? "Requirements unavailable offline" : "No quest or skill requirement");
		return out;
	}

	private String currentAccess(Encounter e) {
		if (locked(e)) return "Locked · " + accessQuest(e) + " unmet";
		List<String> lines = currentRequirements(e);
		if (lines.stream().anyMatch(l -> l.contains("not started") || l.contains("in progress") || l.contains("you have")))
			return "Requirements unmet";
		if (lines.stream().anyMatch(l -> l.contains("not observed") || l.contains("unavailable"))) return "Access unverified";
		return "Requirements met";
	}

	/** A game time, as the game shows it: 1:23 or 1:23.40. */
	static String gameTime(long millis) {
		long centis = Math.round(millis / 10.0), seconds = centis / 100, rest = centis % 100;
		String base = seconds >= 3600
			? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
			: String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
		return rest == 0 ? base : base + String.format(Locale.ROOT, ".%02d", rest);
	}

	private void refreshIndex() {
		int done = 0, zero = 0, saved = 0;
		for (Encounter e : catalog.encounters()) {
			Evidence<Integer> kc = kc(e);
			IndexRow row = indexRows.get(e);
			if (row != null) row.refresh(kc);
			if (kc.status() == EvidenceStatus.STALE && kc.hasValue()) saved++;
			if (current(kc) || kc.status() == EvidenceStatus.STALE && kc.hasValue()) {
				if (kc.value() == 0) zero++;
				else done++;
			}
		}
		if (done == defeated && zero == atZero && saved == savedCounts) return;
		savedCounts = saved;
		defeated = done;
		atZero = zero;
		int total = catalog.encounters().size();
		int unknown = total - done - zero;
		totals.removeAll();
		boolean noCounts = unknown == total;
		totals.add(title(ui, noCounts ? "Boss KC unavailable" : done + " / " + total + " bosses defeated"));
		totals.add(new LedgerProgress(ui, done, zero, total));
		if (noCounts) totals.add(note(ui, "No kill counts observed"));
		else {
			// CHR-002: two short lines instead of one long line that clipped at sidebar width.
			if (saved > 0) totals.add(note(ui, saved + " saved counts"));
			totals.add(note(ui, zero + " at 0 KC"));
			totals.add(note(ui, unknown + " with unknown KC"));
		}
		totals.revalidate();
		totals.repaint();
	}

	private Comparator<Encounter> order() {
		Comparator<Encounter> alphabet = Comparator.comparing(this::name, String.CASE_INSENSITIVE_ORDER);
		switch (sort) {
			case AZ: return alphabet;
			case ZA: return alphabet.reversed();
			case APPROACHES: return Comparator.<Encounter>comparingInt(e -> -e.approaches.size()).thenComparing(alphabet);
			default: return Comparator.<Encounter, Boolean>comparing(e -> e.rank == 0)
				.thenComparingInt(e -> sort == Sort.HARD ? -e.rank : e.rank)
				.thenComparingInt(e -> e.ladderSourceOrder).thenComparing(alphabet);
		}
	}

	private void renderRows() {
		rows.removeAll();
		indexRows.clear();
		List<Encounter> matches = catalog.encounters().stream().filter(e -> category.accepts(group(e)) && e.matches(query)
			&& (approach.equals("all") || e.approaches.contains(approach))).sorted(order()).collect(Collectors.toList());
		if (matches.size() < catalog.encounters().size() && !matches.isEmpty())
			rows.add(note(ui, matches.size() + " of " + catalog.encounters().size() + " bosses"));
		if (matches.isEmpty()) rows.add(note(ui, "No matching bosses."));
		for (Encounter e : matches) {
			IndexRow row = new IndexRow(e);
			indexRows.put(e, row);
			rows.add(row.button);
		}
		revalidate();
		repaint();
	}

	private final class IndexRow {
		final Encounter encounter;
		final String name;
		final TextBlock count = note(ui, "");
		final TextBlock difficulty = note(ui, "");
		final FolioButton button;
		Evidence<Integer> official, manual;
		String accessLabel;

		IndexRow(Encounter encounter) {
			this.encounter = encounter;
			name = name(encounter);
			StackPanel labels = new StackPanel(2);
			labels.add(title(ui, name));
			labels.add(count);
			labels.add(difficulty);
			if (!encounter.approaches.isEmpty()) labels.add(icons(encounter.approaches));
			button = new FolioButton(ui, "chronicle-boss-" + encounter.key, name, portraitRow(encounter, labels, 47, 49),
				() -> open(encounter, false));
			refresh(kc(encounter));
		}

		void refresh(Evidence<Integer> next) {
			Evidence<Integer> nextManual = next.hasValue() ? Evidence.unknown() : manualKc(encounter);
			String nextAccess = access(encounter);
			if (sameCount(official, next) && sameCount(manual, nextManual) && nextAccess.equals(accessLabel)) return;
			String kc = kcLabel(encounter, next, nextManual);
			String level = encounter.difficulty + (locked(encounter) ? " · Locked" : "");
			if (!count.text().equals(kc)) count.setText(kc);
			if (!difficulty.text().equals(level)) difficulty.setText(level);
			String label = name + ", " + kc + ", " + nextAccess + ", " + encounter.difficulty;
			button.getAccessibleContext().setAccessibleName(label);
			button.setToolTipText(label);
			official = next;
			manual = nextManual;
			accessLabel = nextAccess;
		}
	}

	private static boolean sameCount(Evidence<Integer> a, Evidence<Integer> b) {
		return a != null && a.status() == b.status() && (!a.hasValue() || Objects.equals(a.value(), b.value()));
	}

	private JPanel icons(List<String> styles) {
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 3, 0));
		row.setOpaque(false);
		for (String style : styles) row.add(cachedArt(styleIcon(context.assets(), style), CombatCatalog.styleName(style), 13, 13));
		return row;
	}

	private JLabel cachedArt(BufferedImage image, String description, int width, int height) {
		if (image == null) return picture(ui, null, description, width, height);
		Dimension size = new Dimension(width, height);
		Icon scaled = scaledArt.computeIfAbsent(image, ignored -> new LinkedHashMap<>())
			.computeIfAbsent(size, ignored -> icon(image, width, height));
		JLabel label = new JLabel(scaled, SwingConstants.CENTER);
		label.getAccessibleContext().setAccessibleName(description);
		label.setToolTipText(description);
		label.setForeground(ui.palette().muted);
		label.setPreferredSize(size);
		return label;
	}

	private PictureRow portraitRow(Encounter e, JComponent body, int width, int height) {
		return new PictureRow(cachedArt(context.assets().portrait("venenatis".equals(e.key) ? "spindel" : e.key), name(e), width, height), body, width, height, 6);
	}

	private void open(Encounter e, boolean typed) { open(e, typed, Tab.OVERVIEW); }

    private void open(Encounter e, boolean typed, Tab initial) {
		if (selected == null) indexScroll = position(this);
		selected = e;
		fromRoute = typed;
		tab = initial;
		index.setVisible(false);
		details.removeAll();
		detailEvidence = null;
		SegmentedSelector tabs = new SegmentedSelector(ui, "Overview", "Drops", "Trips");
		tabs.setName("chronicle-tabs");
		tabs.getAccessibleContext().setAccessibleName("Encounter detail tabs");
		tabs.setSelected(initial.ordinal());
		tabs.addSelectionListener(i -> { tab = Tab.values()[i]; refreshDetail(); });
		// Keep tab and header controls in place while the observed account values are refreshed.
		details.add(detailBody);
		details.setVisible(true);
		refreshDetail();
		details.add(tabs, 1);
		onBackChanged.run();
		restore(this, tabs, new Point());
	}

	private List<ArchiveRecord> records(Encounter e) {
		return context.snapshot().archive().stream().filter(r -> e.key.equals(r.encounterKey())
			|| r.bossKills().containsKey(e.key) || !sessionLoot(e, r).isEmpty()).collect(Collectors.toList());
	}

	private boolean archiveKnown() {
		Evidence<Boolean> available = context.snapshot().archiveAvailable();
		return available.hasValue() && Boolean.TRUE.equals(available.value());
	}

	private String archiveStatus() {
		if (!context.snapshot().scope().signedIn()) return "Logged out";
		if (!archiveKnown()) return "Archive unavailable";
		return context.snapshot().archive().isEmpty() ? "No saved sessions" : "Saved observations";
	}

	private void refreshDetail() {
		Encounter e = selected;
		List<ArchiveRecord> records = records(e);
		List<Object> evidence = detailEvidence(e, records);
		if (evidence.equals(detailEvidence)) return;
		renderDetailBody(e, records);
		detailEvidence = evidence;
	}

	private List<Object> detailEvidence(Encounter e, List<ArchiveRecord> records) {
		FixtureSnapshot snapshot = context.snapshot();
		List<Object> evidence = new ArrayList<>(List.of(snapshot.scope(), tab, access(e), currentRequirements(e), archiveStatus(), archiveKnown(),
			kcLabel(e, kc(e), manualKc(e))));
		switch (tab) {
			case OVERVIEW:
				if (KINGS.equals(e.key)) {
					for (String king : List.of("rex", "prime", "supreme")) {
						String exactKey = "dagannoth-" + king;
						addCountEvidence(evidence, context.registry().encounter(exactKey).map(EncounterDef::kcKey).orElse(exactKey));
					}
				} else context.registry().encounter(e.key).map(EncounterDef::kcKey).ifPresent(key -> addCountEvidence(evidence, key));
				evidence.add(kcValue(kc(e)));
				evidence.add(displayedValue(personalBest(e)));
				for (FixtureSnapshot.CombatAchievement task : matchingAchievements(e)) {
					evidence.add(List.of(task.name(), task.tier(), displayedValue(task.completed())));
				}
				String kind = "barrows".equals(e.key) ? "chests" : "kills";
				evidence.add(records.stream().map(r -> sessionCount(e, r, kind)).filter(Objects::nonNull).collect(Collectors.toList()));
				break;
			case DROPS:
				// Page matching and qualification use the same scoped inputs as the renderer.
				evidence.add(displayedValue(kc(e)));
                for (var row : BossAcquisitions.progress(context, e.key))
                    evidence.add(List.of(row.drop.itemId(), row.recorded, row.imported, row.currentSession, row.physical,
                        row.log, row.logQuantity, row.historical.map(result -> result.byKc).orElse("")));
                for (FixtureSnapshot.CollectionPage page : matchingCollectionPages(e)) {
					evidence.add(List.of(page.title(), page.items()));
					addCollectionEvidence(snapshot, page.items().keySet(), evidence);
				}
				matchingObservedPages(e).forEach(page -> {
					evidence.add(page);
					addCollectionEvidence(snapshot, page.getValue().keySet(), evidence);
				});
				for (Reward reward : e.rewards) {
					if (reward.id != null) evidence.add(snapshot.collectionItemStatus(reward.id));
				}
				for (ArchiveRecord record : records) evidence.add(List.of(sessionLoot(e, record), record.itemNames()));
				for (ImportedLoot row : matchingImported(e)) evidence.add(List.of(row.name(), row.encounters(), row.items()));
				break;
			case TRIPS:
				String unit = "barrows".equals(e.key) ? "chests" : "kills";
				for (ArchiveRecord record : records) {
					evidence.add(Arrays.asList(record.id(), record.started(), sessionCount(e, record, unit)));
				}
				for (ImportedLoot row : matchingImported(e)) evidence.add(List.of(row.name(), row.encounters()));
				break;
			default: throw new AssertionError(tab);
		}
		return evidence;
	}

	private void addCountEvidence(List<Object> evidence, String key) {
		FixtureSnapshot snapshot = context.snapshot();
		evidence.add(kcValue(snapshot.officialKc(key)));
		evidence.add(displayedValue(snapshot.manualKc(key)));
		evidence.add(context.canEnterManualKc(snapshot.scope(), key));
	}

	// These controls display status and value. Evidence timestamps matter only where they resolve competing observations.
	private static List<?> displayedValue(Evidence<?> evidence) {
		return evidence.hasValue() ? List.of(evidence.status(), evidence.value()) : List.of(evidence.status());
	}

	private static void addCollectionEvidence(FixtureSnapshot snapshot, Set<Integer> items, List<Object> evidence) {
		for (int id : items) evidence.add(List.of(id, snapshot.collectionItemStatus(id), snapshot.collectionQuantity(id)));
	}

	private void renderDetailBody(Encounter e, List<ArchiveRecord> records) {
		stopOdds();
		detailBody.removeAll();
		// The hero belongs before the stable tabs; only the body changes on a tab switch.
		StackPanel names = new StackPanel(2);
		names.add(title(ui, name(e)));
		names.add(note(ui, group(e) + " · " + e.difficulty));
		names.add(text(ui, kcLabel(e, kc(e), manualKc(e))));
		names.add(note(ui, currentAccess(e)));
		if (!e.approaches.isEmpty()) names.add(icons(e.approaches));
		Card hero = new Card(ui, null).addAll(portraitRow(e, names, 53, 64));
		if (details.getComponentCount() > 0 && details.getComponent(0) != detailBody) details.remove(0);
		details.add(hero, 0);
		WildernessSafety.Result risk = WildernessSafety.boss(context.snapshot(), e.key, e.category);
		if (risk.wilderness()) detailBody.add(WildernessWarnings.card(ui, risk));
		switch (tab) {
			case OVERVIEW: overview(e, records); break;
			case DROPS: drops(e, records); break;
			case TRIPS: trips(e, records); break;
			default: throw new AssertionError(tab);
		}
		if (locked(e)) {
			String milestone = "brutus".equals(e.key) ? "the-ides-of-milk" : "dragon-slayer-ii";
			detailBody.add(button(ui, "Plan unmet access requirement", "chronicle-plan",
				() -> context.navigate(RouteId.PATHFINDER, RouteRequest.Param.MILESTONE, milestone)));
		}
		detailBody.add(button(ui, "Open in Outfitter", "chronicle-outfit",
			() -> context.navigate(RouteId.OUTFIT, RouteRequest.Param.ENCOUNTER, e.key)));
		detailBody.add(note(ui, context.snapshot().scope().live() ? "Reference catalog" : "Reference catalog · offline review"));
		revalidate();
		repaint();
	}

	private void overview(Encounter e, List<ArchiveRecord> records) {
		Card own = new Card(ui, "Your record");
		if (KINGS.equals(e.key)) {
			for (String king : List.of("rex", "prime", "supreme")) {
				String exactKey = "dagannoth-" + king;
				String key = context.registry().encounter(exactKey).map(EncounterDef::kcKey).orElse(exactKey);
				own.add(text(ui, CombatCatalog.styleName(king) + " KC: " + kcValue(context.snapshot().officialKc(key))));
				manualCount(own, key, CombatCatalog.styleName(king));
			}
		} else {
			own.add(text(ui, "Official KC: " + kcValue(kc(e))));
			String key = context.registry().encounter(e.key).map(EncounterDef::kcKey).orElse(null);
			if (key != null) manualCount(own, key, name(e));
		}
		String kind = "barrows".equals(e.key) ? "chests" : "kills";
		List<Long> counts = records.stream().map(r -> sessionCount(e, r, kind)).filter(Objects::nonNull)
			.collect(Collectors.toList());
		own.add(text(ui, "Recorded trip " + kind + ": " + (counts.isEmpty() ? "Unknown" : quantity(counts.stream().mapToLong(Long::longValue).sum()))));
		Evidence<Long> best = personalBest(e);
		own.add(note(ui, "Personal best: " + (best.hasValue()
			? String.format(Locale.ROOT, "%s · %s", gameTime(best.value()),
				best.status() == EvidenceStatus.STALE ? "saved game log" : "game log")
			: "Unknown")));
		detailBody.add(own);
		combatAchievements(e);
		// CHR-002: the overview answers what the fight is and whether this account can do it now. Archived research,
		// its quality notes and sources are one click away instead of in the way.
		Card encounter = new Card(ui, "Encounter");
		encounter.add(text(ui, "Difficulty: " + e.difficulty));
		encounter.add(text(ui, "Approaches: " + styles(e.approaches)));
		if (!e.area.isEmpty()) encounter.add(text(ui, "Location: " + e.area));
		encounter.add(text(ui, "Current access"));
		for (String line : currentRequirements(e)) encounter.add(note(ui, line));
		StackPanel research = new StackPanel(3);
		research.setOpaque(false);
		research.add(text(ui, "Archived loadouts: " + (e.kits.isEmpty() ? "None archived" : styles(List.copyOf(e.kits.keySet())))));
		if (!e.strategy.isEmpty()) research.add(note(ui, e.strategy));
		if (!e.accessReference.isEmpty()) research.add(note(ui, "Historical access notes (archived research, not this account): " + e.accessReference));
		if (!e.strategyQuality.isEmpty()) research.add(note(ui, e.strategyQuality));
		research.add(note(ui, "Saved data: " + archiveStatus()));
		addSource(research, ui, "Strategy source", e.strategySource, false);
		if (!e.wiki.equals(e.strategySource)) addSource(research, ui, "OSRS Wiki reference", e.wiki, false);
		encounter.add(new Expandable(ui, "Research and evidence", research));
		detailBody.add(encounter);
	}

	private static String identity(String s) {
		return s.strip().toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceAll("[^a-z0-9]", "");
	}
	private List<FixtureSnapshot.CombatAchievement> matchingAchievements(Encounter e) {
		return context.snapshot().combatAchievements().values().stream()
			.filter(t -> exactName(e, t.boss()) || (KINGS.equals(e.key)
				&& context.registry().encounter(e.key).stream().flatMap(d -> d.kcKeys().stream())
					.anyMatch(k -> identity(k).equals(identity(t.boss())))))
			.sorted(Comparator.comparingInt(FixtureSnapshot.CombatAchievement::tier)
				.thenComparing(t -> t.name())).collect(Collectors.toList());
	}

	private void combatAchievements(Encounter e) {
		List<FixtureSnapshot.CombatAchievement> tasks = matchingAchievements(e);
		Card card = new Card(ui, "Combat achievements");
		if (tasks.isEmpty()) card.add(note(ui, "No matching game task observations yet."));
		else {
			long done = tasks.stream().filter(t -> t.completed().hasValue() && t.completed().value()).count();
			card.add(note(ui, done + "/" + tasks.size() + " completed · observed tasks"));
			for (var t : tasks) {
				Evidence<Boolean> state=t.completed();
				String label=!state.hasValue()?"Unknown":Boolean.TRUE.equals(state.value())?"Completed":"Incomplete";
				if(state.status()==EvidenceStatus.STALE)label+=" · saved";
				card.add(text(ui, t.name()));
				card.add(note(ui, List.of("Easy","Medium","Hard","Elite","Master","Grandmaster").get(t.tier()-1)+" · "+label));
			}
		}
		detailBody.add(card);
	}

	private void manualCount(Card card, String key, String label) {
		if (context.snapshot().officialKc(key).hasValue()) return;
		Evidence<Integer> manual = context.snapshot().manualKc(key);
		if (manual.hasValue()) card.add(note(ui, label + " manual count: " + quantity(manual.value()) + " (unverified)"));
		AccountScope scope = context.snapshot().scope();
		if (!context.canEnterManualKc(scope, key)) return;
		card.add(button(ui, manual.hasValue() ? "Edit manual count" : "Enter manual count", "chronicle-manual-" + key, () -> {
			if (!context.canEnterManualKc(scope, key)) return;
			JOptionPane editor = new JOptionPane("Enter " + label + " lifetime count (unverified):",
				JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
			editor.setWantsInput(true);
			editor.setInitialSelectionValue(manual.hasValue() ? Integer.toString(manual.value()) : "");
			javax.swing.JDialog dialog = editor.createDialog(this, "Manual kill count");
			manualEditor = dialog;
			try { dialog.setVisible(true); }
			finally { dialog.dispose(); manualEditor = null; }
			if (!Integer.valueOf(JOptionPane.OK_OPTION).equals(editor.getValue())
					|| !(editor.getInputValue() instanceof String) || !context.canEnterManualKc(scope, key)) return;
			String raw = (String) editor.getInputValue();
			try {
				int value = Integer.parseInt(raw.strip());
				if (value < 0) throw new NumberFormatException("negative count");
				if (!context.enterManualKc(scope, key, value))
					JOptionPane.showMessageDialog(this, "Account or official count changed. No manual count saved.");
			} catch (NumberFormatException invalid) {
				JOptionPane.showMessageDialog(this, "Enter a whole number from 0 to " + Integer.MAX_VALUE + ".");
			}
		}));
	}

	@Override public void dispose() {
		stopActivity.run();
		stopOdds();
		if (manualEditor != null) manualEditor.dispose();
		scaledArt.clear();
	}

	private static String styles(List<String> styles) {
		return styles.isEmpty() ? "Unknown" : styles.stream().map(CombatCatalog::styleName).collect(Collectors.joining(", "));
	}

	private void stopOdds() {
		if (oddsWorker != null) oddsWorker.cancel(true);
		oddsWorker = null;
	}

	private void targetOdds(Card card, Encounter e, DropOdds.Result result) {
		AccountScope scope = context.snapshot().scope();
		if (result.targets == null || !scope.live()) return;
		var preferences = context.dropPreferences();
		Set<String> picked = new java.util.LinkedHashSet<>(preferences.selected(scope));
		picked.retainAll(result.keys);
		SegmentedSelector mode = new SegmentedSelector(ui, "ANY", "ALL");
		mode.setName("chronicle-drop-mode");
		mode.getAccessibleContext().setAccessibleName("Chances of at least one target or all targets");
		mode.setSelected(preferences.all(scope, e.key) ? 1 : 0);
		card.add(mode);
		StackPanel summary = new StackPanel(2);
		StackPanel options = new StackPanel(2);
		options.add(note(ui, "Leave all unchecked to use the full list."));
		for (int i = 0; i < result.keys.size(); i++) {
			String key = result.keys.get(i);
			var option = button(ui, result.includedDrops.get(i), "chronicle-drop-" + i, () -> {
				if (!scope.equals(context.snapshot().scope()) || selected != e || tab != Tab.DROPS) return;
				preferences.toggle(scope, key);
				if (!picked.remove(key)) picked.add(key);
				showTargetOdds(e, scope, result, picked, mode.selected() == 1, summary);
			});
			option.setSelected(picked.contains(key));
			option.addActionListener(event -> option.setSelected(!option.isSelected()));
			options.add(option);
		}
		card.add(new Expandable(ui, "Choose drop targets", options));
		card.add(summary);
		card.add(note(ui, "Modeled chances only. Recorded loot appears separately."));
		mode.addSelectionListener(i -> {
			if (!scope.equals(context.snapshot().scope()) || selected != e || tab != Tab.DROPS) return;
			preferences.mode(scope, e.key, i == 1);
			showTargetOdds(e, scope, result, picked, i == 1, summary);
		});
		showTargetOdds(e, scope, result, picked, mode.selected() == 1, summary);
	}

	private void showTargetOdds(Encounter e, AccountScope scope, DropOdds.Result result, Set<String> picked,
			boolean all, StackPanel summary) {
		stopOdds();
		Set<String> keys = picked.isEmpty() ? Set.copyOf(result.keys) : Set.copyOf(picked);
		List<String> labels = new ArrayList<>();
		for (int i = 0; i < result.keys.size(); i++)
			if (keys.contains(result.keys.get(i))) labels.add(result.includedDrops.get(i));
		summary.removeAll();
		summary.add(note(ui, picked.isEmpty() ? "Full modeled list" : "Targets · " + String.join(", ", labels)));
		summary.add(note(ui, "Calculating…"));
		summary.revalidate();
		summary.repaint();
		// ALL uses inclusion-exclusion repeatedly for the milestone search. Never run it on the EDT.
		oddsWorker = new javax.swing.SwingWorker<List<String>, Void>() {
			@Override protected List<String> doInBackground() { return result.targets.describe(keys, all); }
			@Override protected void done() {
				if (oddsWorker != this || isCancelled() || selected != e || tab != Tab.DROPS
						|| !scope.equals(context.snapshot().scope())) return;
				oddsWorker = null;
				summary.remove(1);
				try { for (String line : get()) summary.add(text(ui, line)); }
				catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
				catch (java.util.concurrent.ExecutionException failed) { summary.add(note(ui, "Odds unavailable")); }
				summary.revalidate();
				summary.repaint();
			}
		};
		oddsWorker.execute();
	}

	private void drops(Encounter e, List<ArchiveRecord> records) {
        Card unique = new Card(ui, "Unique Drops");
        List<BossAcquisitions.Progress> progress = BossAcquisitions.progress(context, e.key);
        Set<Integer> shown = new java.util.HashSet<>();
        for (var row : progress) {
            var drop = row.drop;
            shown.addAll(gg.feral.burrow.core.RareDropTable.equivalentIds(drop.itemId()));
            StackPanel label = new StackPanel(2);
            label.add(title(ui, drop.name()));
            label.add(text(ui, row.recordedLabel() + " · " + row.logLabel()));
            label.add(note(ui, "Base rate " + drop.rateText()));
            row.historical.ifPresentOrElse(result -> {
                label.add(note(ui, result.byKc));
                label.add(note(ui, "Expected successes " + result.expected + " · Next eligible kill " + result.nextEligible));
            }, () -> label.add(note(ui, "Historical odds unavailable")));
            StackPanel evidence = new StackPanel(2);
            if (drop.condition() != null) evidence.add(note(ui, drop.condition()));
            if (row.historical.isEmpty())
                evidence.add(note(ui, "Requires a verified eligible roll count and a supported probability model."));
            evidence.add(note(ui, "Saved sessions ×" + row.recorded + " · Imported ×" + row.imported
                + (row.currentSession > 0 ? " · This session ×" + row.currentSession : "")));
            if (row.physical > 0) evidence.add(note(ui, "In currently observed containers ×" + row.physical));
            evidence.add(note(ui, "Lifetime quantity unknown. Sources may overlap."));
            label.add(new Expandable(ui, "Evidence and conditions", evidence));
            addReward(unique, label, drop.name(), drop.itemId());
        }
        for (Reward reward : e.rewards) {
            if (reward.id != null && shown.contains(reward.id)) continue;
            StackPanel label = new StackPanel(2);
            label.add(title(ui, reward.name));
            label.add(note(ui, "Abyssal bludgeon components".equals(reward.name)
                ? "Base rate 62/128 per offering for any bludgeon piece"
                : "Base rate unavailable"));
            if (reward.id != null)
                label.add(note(ui, "Log " + collectionLabel(context.snapshot().collectionItemStatus(reward.id)).toLowerCase(Locale.ROOT)));
            if (!reward.condition.isEmpty() || !reward.note.isEmpty())
                label.add(new Expandable(ui, "Drop conditions", note(ui, (reward.condition + " " + reward.note).strip())));
            addReward(unique, label, reward.name, reward.spriteId);
        }
        if (progress.isEmpty() && e.rewards.isEmpty()) unique.add(note(ui, "No sourced drop list."));
        String source = e.rewardSource.isEmpty() ? e.wiki : e.rewardSource;
        addSource(unique, ui, "Drop reference", source, false);
        List<String> conditions = new java.util.ArrayList<>(e.rewardGaps);
        BossAcquisitions.tables(name(e)).forEach(table -> {
            if (!table.rateNote().isBlank()) conditions.add(table.rateNote());
            conditions.addAll(table.notModelled());
            conditions.addAll(table.gaps());
        });
        if (!conditions.isEmpty()) unique.add(new Expandable(ui, "Encounter mechanics",
            note(ui, String.join(" · ", new java.util.LinkedHashSet<>(conditions)))));
        detailBody.add(unique);

        Card odds = new Card(ui, "Cumulative drop odds");
        DropOdds.forAccount(context, e.key, null).ifPresentOrElse(result -> {
            odds.add(title(ui, result.byKc));
            odds.add(note(ui, "At least one from the full list · " + String.join(", ", result.includedDrops)));
            targetOdds(odds, e, result);
        }, () -> odds.add(note(ui, "Unknown · needs eligible official KC and a supported drop table.")));
        detailBody.add(odds);
        collectionLog(e, records);

		Card observed = new Card(ui, "Recorded session loot");
		Map<Integer, Long> totals = new TreeMap<>();
		Map<Integer, String> names = new LinkedHashMap<>();
		for (ArchiveRecord record : records) {
			sessionLoot(e, record).forEach((id, count) -> {
				totals.merge(id, count, Long::sum);
				String name = record.itemNames().get(id);
				if (name != null) names.putIfAbsent(id, name);
			});
		}
		totals.forEach((id, count) -> addItem(observed, id, names.getOrDefault(id, context.registry().itemName(id)), "× " + quantity(count)));
		if (totals.isEmpty()) observed.add(note(ui, archiveKnown() ? "No matching loot in saved sessions." : "Session archive unavailable."));
		detailBody.add(new Expandable(ui, "Recorded session loot", observed));
		addImported(e, true);
	}

    private void addReward(Card card, JComponent label, String name, Integer spriteId) {
        JComponent sprite = spriteId == null ? picture(ui, null, name, 25, 27)
            : com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.livePicture(ui,
                () -> catalog.itemImage(context.assets(), spriteId), name, 25, 27);
        PictureRow row = new PictureRow(sprite, label, 25, 27, 5);
        row.setName("chronicle-reward");
        card.add(row);
    }

    private void addItem(Card card, int id, String name, String detail) {
        boolean unresolved = name.equals("Item " + id);
        TextBlock label = text(ui, (unresolved ? "Unknown item (" + id + ")" : name) + " " + detail);
        if (unresolved) context.assets().resolveItemName(id, resolved -> label.setText(resolved + " " + detail));
        card.add(new PictureRow(com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.livePicture(ui,
            () -> catalog.itemImage(context.assets(), id), unresolved ? "Item sprite" : name, 25, 27), label, 25, 27, 5));
    }

	private boolean exactName(Encounter encounter, String candidate) {
		String match = identity(candidate);
		if (match.isEmpty() || !(match.equals(identity(name(encounter))) || match.equals(identity(encounter.key)))) return false;
		return context.registry().encounters().stream().noneMatch(other -> !other.key().equals(encounter.key)
			&& (match.equals(identity(other.name())) || match.equals(identity(other.key()))));
	}

	private boolean logPageMatches(Encounter e, String title) {
		if (exactName(e, title)) return true;
		switch (e.key) {
			case "barrows": return "barrowschests".equals(identity(title));
			case "callisto": case "artio": return "callistoandartio".equals(identity(title));
			case "vetion": case "calvarion": return "vetionandcalvarion".equals(identity(title));
			case "venenatis": case "spindel": return "venenatisandspindel".equals(identity(title));
			default: return false;
		}
	}

	private Evidence<Long> personalBest(Encounter e) {
		List<Evidence<Long>> matches = context.snapshot().nativeCounts().entrySet().stream()
			.filter(row -> row.getKey().startsWith("page:") && row.getKey().endsWith(":pb-ms"))
			.filter(row -> exactName(e, row.getKey().substring(5, row.getKey().length() - 6)))
			.map(Map.Entry::getValue).collect(Collectors.toList());
		return matches.size() == 1 ? matches.get(0) : Evidence.unknown();
	}

	static String collectionLabel(Evidence<Boolean> e) {
		if (!e.hasValue() || (!e.value() && e.status() == EvidenceStatus.STALE)) return "Unknown";
		return e.value() ? (e.status() == EvidenceStatus.STALE ? "Obtained · saved" : "Obtained") : "Missing";
	}

	private List<FixtureSnapshot.CollectionPage> matchingCollectionPages(Encounter e) {
		return context.snapshot().cataloguedCollectionPages().values().stream()
			.filter(p -> Set.of("Bosses", "Raids", "Minigames").contains(p.category()) && logPageMatches(e, p.title()))
			.collect(Collectors.toList());
	}

	private List<Map.Entry<String, Map<Integer, Evidence<Boolean>>>> matchingObservedPages(Encounter e) {
		return context.snapshot().collectionPages().entrySet().stream()
			.filter(p -> logPageMatches(e, p.getKey())).collect(Collectors.toList());
	}

	private void collectionLog(Encounter e, List<ArchiveRecord> records) {
		Card log = new Card(ui, "Collection Log");
		FixtureSnapshot snapshot = context.snapshot();
		List<FixtureSnapshot.CollectionPage> pages = matchingCollectionPages(e);
		Map<Integer, Evidence<Boolean>> items = Map.of();
		String pageTitle = null;
		if (pages.size() == 1) {
			pageTitle = pages.get(0).title();
			items = pages.get(0).items();
		} else if (pages.isEmpty()) {
			List<Map.Entry<String, Map<Integer, Evidence<Boolean>>>> observed = matchingObservedPages(e);
			if (observed.size() == 1) items = observed.get(0).getValue();
		}
		if (items.isEmpty()) {
			log.add(note(ui, pages.size() > 1 ? "More than one game page matches." : "Boss page evidence unavailable."));
			if (snapshot.scope().live())
				log.add(button(ui, "Account Capture", "chronicle-account-capture", () -> context.navigate(RouteId.CAPTURE)));
		} else {
			Map<Integer, Evidence<Boolean>> display = new TreeMap<>();
			items.forEach((id, pageItem) -> display.put(id, collectionStatus(pageItem, snapshot.collectionItemStatus(id))));
			long obtained = display.values().stream().filter(row -> row.hasValue() && row.value()).count();
			boolean fullyKnown = display.values().stream().allMatch(row -> !collectionLabel(row).equals("Unknown"));
			log.add(note(ui, (pageTitle == null ? "Game page" : pageTitle) + " · " + obtained + "/" + display.size()
				+ (fullyKnown ? " obtained" : " confirmed obtained")));
			display.forEach((id, status) -> {
				String name = e.rewards.stream().filter(r -> r.id != null && r.id == id).map(r -> r.name)
					.findFirst().orElseGet(() -> context.registry().itemName(id));
				Evidence<Integer> amount = snapshot.collectionQuantity(id);
				String count = status.hasValue() && status.value() && amount.hasValue()
					? " × " + quantity(amount.value()) + (amount.status() == EvidenceStatus.STALE && status.status() != EvidenceStatus.STALE ? " saved" : "") : "";
				addItem(log, id, name, "· " + collectionLabel(status) + count);
			});
		}
		if (snapshot.scope().live()) {
			Map<Integer, BossAcquisitions.Drop> drops = new TreeMap<>();
			for (ArchiveRecord record : records)
				for (var drop : BossAcquisitions.observed(record, name(e))) drops.putIfAbsent(drop.id, drop);
			drops.values().forEach(drop -> addItem(log, drop.id, drop.name, "· observed in a saved trip"));
		}
		detailBody.add(log);
	}

	private static Evidence<Boolean> collectionStatus(Evidence<Boolean> page, Evidence<Boolean> item) {
		if (!item.hasValue()) return page;
		if (!page.hasValue()) return item;
		if (!item.value() && page.value()) return page;
		if (!page.value() && item.value()) return item;
		if (page.status() != EvidenceStatus.STALE && item.status() == EvidenceStatus.STALE) return page;
		return item.observedAt().isBefore(page.observedAt()) ? page : item;
	}

	private Long sessionCount(Encounter e, ArchiveRecord record, String kind) {
		if ("kills".equals(kind) && record.bossKills().containsKey(e.key)) return record.bossKills().get(e.key);
		if (e.key.equals(record.encounterKey()) && kind.equalsIgnoreCase(record.unitLabel()) && record.count().hasValue())
			return record.count().value().longValue();
		return null;
	}

	private Map<Integer, Long> sessionLoot(Encounter e, ArchiveRecord record) {
		if (!context.snapshot().scope().live() && e.key.equals(record.encounterKey())) return record.loot();
		Map<Integer, Long> loot = new TreeMap<>();
		record.lootBySource().forEach((label, items) -> {
			int split = label.indexOf(" / ");
			if (split > 0 && lootSource(e, label.substring(0, split), label.substring(split + 3)))
				items.forEach((id, amount) -> loot.merge(id, amount, Long::sum));
		});
		return loot;
	}

	private boolean lootSource(Encounter e, String type, String label) {
		return context.registry().encounter(e.key).map(encounter -> BossAcquisitions.matches(encounter, type, label)).orElse(false);
	}

	private List<ImportedLoot> matchingImported(Encounter e) {
		return context.snapshot().importedLoot().stream().filter(row -> lootSource(e, row.type(), row.name())).collect(Collectors.toList());
	}

	private void addImported(Encounter e, boolean showItems) {
		List<ImportedLoot> matches = matchingImported(e);
		if (matches.isEmpty()) return;
		Card tracker = new Card(ui, "Imported RuneLite aggregates");
		for (ImportedLoot row : matches) {
			tracker.add(note(ui, row.name() + " · " + quantity(row.encounters()) + " Loot Tracker encounters"));
			if (showItems) row.items().forEach((id, amount) -> addItem(tracker, id, context.registry().itemName(id), "× " + quantity(amount)));
		}
		detailBody.add(showItems ? new Expandable(ui, "Imported RuneLite loot", tracker) : tracker);
	}

	private void trips(Encounter e, List<ArchiveRecord> records) {
		Card trips = new Card(ui, "Recorded sessions");
		if (!archiveKnown()) trips.add(note(ui, "Archive unavailable."));
		else if (records.isEmpty()) trips.add(note(ui, "No matching saved sessions."));
		else for (ArchiveRecord record : records) {
			String kind = "barrows".equals(e.key) ? "chests" : "kills";
			Long units = sessionCount(e, record, kind);
			String metric = units == null ? "Count unavailable" : quantity(units) + " " + kind;
			StackPanel body = new StackPanel(2);
			body.add(title(ui, name(e)));
			body.add(note(ui, UTC_DATE.format(record.started()) + " · " + metric));
			trips.add(new FolioButton(ui, "chronicle-trip-" + record.id(), name(e) + " saved session · " + metric,
				portraitRow(e, body, 35, 34), () -> context.navigate(RouteId.FILES, RouteRequest.Param.SESSION, record.id())));
		}
		detailBody.add(trips);
		addImported(e, false);
	}

	/** A detail opened from the index is a local level; one opened by a typed entry is not, so Back returns to its sender. */
	@Override public boolean hasLocalBack() { return selected != null && !fromRoute; }

	@Override public void localBack() {
		if (selected == null) return;
		stopOdds();
		IndexRow opener = indexRows.get(selected);
		selected = null;
		detailEvidence = null;
		fromRoute = false;
		details.removeAll();
		details.setVisible(false);
		index.setVisible(true);
		refreshIndex();
		onBackChanged.run();
		restore(this, opener == null ? search : opener.button, indexScroll);
	}

	@Override public void setLocalBackListener(Runnable listener) { onBackChanged = listener; }

	@Override public void routeShown(RouteRequest request, boolean returning) {
		if (returning) return;
		if (request == null || (request.param() != RouteRequest.Param.ENCOUNTER
                && request.param() != RouteRequest.Param.ENCOUNTER_DROPS)) {
			// A plain visit drops a sender's typed detail (as Pathfinder drops its access context); returning keeps it.
			if (selected != null && fromRoute) localBack();
			return;
		}
		Encounter e = catalog.encounter(request.paramId());
		if (e != null) open(e, true, request.param() == RouteRequest.Param.ENCOUNTER_DROPS ? Tab.DROPS : Tab.OVERVIEW);
	}

	private static final class LedgerProgress extends JComponent implements HeightForWidth {
		private final UiContext ui;
		private final int done, zero, total;

		LedgerProgress(UiContext ui, int done, int zero, int total) {
			this.ui = ui;
			this.done = done;
			this.zero = zero;
			this.total = total;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(1, 7); }
		@Override public int heightForWidth(int width) { return 7; }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D copy = Paints.prepare(g);
			copy.setColor(ui.palette().trough);
			copy.fillRect(0, 0, getWidth(), getHeight());
			int verified = getWidth() * done / total;
			copy.setColor(ui.palette().accent);
			copy.fillRect(0, 0, verified, getHeight());
			copy.setColor(ui.palette().accentDim);
			copy.fillRect(verified, 0, getWidth() * zero / total, getHeight());
			copy.setColor(ui.palette().border);
			copy.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			copy.dispose();
		}
	}
}
