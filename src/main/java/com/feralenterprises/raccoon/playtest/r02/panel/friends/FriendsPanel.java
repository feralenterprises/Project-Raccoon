package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.FriendsCatalog.EncounterLink;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.FriendsCatalog.Method;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.FriendsCatalog.Pet;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.component.Card;
import com.feralenterprises.raccoon.ui.component.Expandable;
import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.SearchField;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.ColumnsPanel;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.shell.LocalBack;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.text.NumberFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

final class FriendsPanel extends StackPanel implements LocalBack, Disposable {
	private enum View { HOME, HUNT, ALBUM, WISHLIST, ARRIVALS, COMPANIONS, PET, METHODS, HELP }

	private enum Status {
		ALL("All statuses"), OBTAINED("Obtained"), ABSENT("Not yet obtained"), UNKNOWN("Unknown"), UNMAPPED("Not mapped");
		final String label;
		Status(String label) { this.label = label; }
	}

	private final RouteContext context;
	private final FriendsCatalog catalog;
	private final UiContext ui;
	private final AccountScope scope;
	private final Set<String> wishlist = new LinkedHashSet<>();
	private final Deque<Location> history = new ArrayDeque<>();
	private final StackPanel body = new StackPanel(5);
	private final Map<TextBlock, Supplier<String>> huntLabels = new LinkedHashMap<>();
	private final RButton homeTab, huntTab, albumTab;
	private final Runnable stopActivity;
	private View view = View.HOME;
	private String petKey, hunt, query = "", category = "";
	private Status filter = Status.ALL;
	private StackPanel totals, results;
	private Runnable changed = () -> { };

	FriendsPanel(RouteContext context, FriendsCatalog catalog) {
		super(5);
		this.context = context;
		this.catalog = catalog;
		ui = context.ui();
		scope = context.snapshot().scope();
		var intent = context.friendsPreferences().load(scope);
		for (String key : intent.wishlist) if (catalog.pet(key) != null) wishlist.add(key);
		if (intent.hunt != null && catalog.pet(intent.hunt) != null) hunt = intent.hunt;
		setName("r02-friends");

		ColumnsPanel tabs = new ColumnsPanel(3, 4);
		homeTab = button("friends-home", "Home", () -> open(View.HOME));
		huntTab = button("friends-hunt", "Hunt", () -> open(View.HUNT));
		albumTab = button("friends-album", "Album", () -> open(View.ALBUM));
		tabs.add(homeTab);
		tabs.add(huntTab);
		tabs.add(albumTab);
		add(tabs);
		add(body);
		getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "friendsBack");
		getActionMap().put("friendsBack", new AbstractAction() {
			@Override public void actionPerformed(ActionEvent event) { localBack(); }
		});
		context.onSnapshot(this::observationsChanged);
		stopActivity = context.activityFeed().onChange(() -> {
			if (currentScope()) updateHuntLabels();
		});
		render();
	}

	private void observationsChanged(FixtureSnapshot snapshot) {
		if (!scope.equals(snapshot.scope())) return;
		if (view == View.ALBUM) {
			updateTotals(totals);
			updateResults();
		} else if (view == View.HOME || view == View.PET || view == View.HUNT || view == View.WISHLIST || view == View.ARRIVALS) {
			refresh();
		}
		updateHuntLabels();
	}

	@Override public void dispose() { stopActivity.run(); }

	private void updateHuntLabels() {
		huntLabels.forEach((label, value) -> {
			String updated = value.get();
			if (!label.text().equals(updated)) label.setText(updated);
		});
	}

	private Evidence<Ownership> evidence(String key) {
		return currentScope() && scope.signedIn()
			? PetHuntEvidence.ownership(context.snapshot(), key, catalog.pet(key).itemIds) : Evidence.unknown();
	}

	private static Status status(Evidence<Ownership> evidence) {
		switch (evidence.status()) {
			case VERIFIED: return evidence.value() == Ownership.OBTAINED ? Status.OBTAINED : Status.ABSENT;
			case VERIFIED_ABSENT: return Status.ABSENT;
			case NOT_APPLICABLE: return Status.UNMAPPED;
			default: return Status.UNKNOWN;
		}
	}

	private static String statusLabel(Evidence<Ownership> evidence) {
		if (evidence.status() == EvidenceStatus.STALE)
			return evidence.value() == Ownership.OBTAINED ? "Last seen obtained" : "Last seen not obtained";
		if (evidence.status() == EvidenceStatus.UNAVAILABLE) return "Unknown · observation unavailable";
		return status(evidence).label;
	}

	private boolean currentScope() {
		var snapshot = context.snapshot();
		return snapshot != null && scope.equals(snapshot.scope());
	}

	private void render() {
		body.removeAll();
		huntLabels.clear();
		totals = null;
		results = null;
		View primary = primary(view) ? view : view == View.METHODS ? View.HUNT : history.stream()
			.map(entry -> entry.view).filter(FriendsPanel::primary).findFirst().orElse(View.HOME);
		homeTab.setSelected(primary == View.HOME);
		huntTab.setSelected(primary == View.HUNT);
		albumTab.setSelected(primary == View.ALBUM);
		switch (view) {
			case HOME: home(); break;
			case ALBUM: album(); break;
			case WISHLIST: wishlist(); break;
			case HUNT: hunt(); break;
			case ARRIVALS: arrivals(); break;
			case COMPANIONS: companions(); break;
			case PET: pet(catalog.pet(petKey)); break;
			case METHODS: methodsPage(catalog.pet(petKey)); break;
			case HELP: help(); break;
			default: throw new AssertionError(view);
		}
		revalidate();
		repaint();
	}

	private static boolean primary(View view) { return view == View.HOME || view == View.HUNT || view == View.ALBUM; }

	private void home() {
		StackPanel counts = new StackPanel(2);
		int seen = updateTotals(counts);
		Card collection = new Card(ui, "Your collection");
		collection.add(counts);
		collection.add(button("friends-family-album", "Browse pets (" + catalog.roster.size() + ")", () -> open(View.ALBUM)));
		if (seen < catalog.roster.size() && context.settingsAccountSnapshot() != null)
			collection.add(button("friends-sync", "Sync Collection Log ›", () -> context.navigate(RouteId.CAPTURE)));
		body.add(collection);

		Card task = new Card(ui, "Active hunt");
		if (hunt == null) task.add(shortcut("friends-find-hunt", "Choose a pet", "Browse the collection", "rocky", View.ALBUM));
		else {
			Pet pet = catalog.pet(hunt);
			task.add(shortcut("friends-active-hunt", pet.name, statusLabel(evidence(hunt)), hunt, View.HUNT));
			task.add(huntLabel(() -> summaryChance(pet)));
		}
		body.add(task);

		Card journal = new Card(ui, "Field journal");
		journal.add(shortcut("friends-wishlist", "Wishlist", wishlist.size() + " saved", "giant_squirrel", View.WISHLIST));
		journal.add(shortcut("friends-arrivals", "Observed pets", "Verified Collection Log entries", "chompy_chick", View.ARRIVALS));
		journal.add(shortcut("friends-companions", "Cats & dogs", "Trade information", "cat", View.COMPANIONS));
		body.add(journal);
	}
	private JComponent shortcut(String id, String title, String line, String key, View destination) {
		StackPanel text = new StackPanel(1);
		text.add(button(id, title, () -> open(destination)));
		text.add(note(line));
		return new ImageRow(sprite(key, 35), text, 35, 35);
	}

	private int updateTotals(StackPanel counts) {
		int obtained = 0, absent = 0, unknown = 0, unmapped = 0, savedObtained = 0;
		for (Pet pet : catalog.roster) {
			var row = evidence(pet.key);
			if (row.status() == EvidenceStatus.STALE && row.value() == Ownership.OBTAINED) savedObtained++;
			switch (status(row)) {
				case OBTAINED: obtained++; break;
				case ABSENT: absent++; break;
				case UNMAPPED: unmapped++; break;
				default: unknown++;
			}
		}
		int observed = obtained + absent;
		counts.removeAll();
		ColumnsPanel row = new ColumnsPanel(3, 3);
		if (observed == 0) counts.add(note("Your pets appear here after a Collection Log sync."));
		else {
			row.add(countCell(Integer.toString(obtained), "Obtained"));
			row.add(countCell(Integer.toString(absent), "Not yet"));
			row.add(countCell(Integer.toString(unknown), "Not checked"));
			counts.add(row);
		}
		if (unmapped > 0) counts.add(note(unmapped + " not mapped"));
		// Owner live audit 2026-12-12: "Obtained —" beside "Last seen obtained · 1" read as a contradiction. The dash is
		// this login's reading; the saved count is from an earlier one, and says so.
		if (savedObtained > 0) counts.add(note(savedObtained + " obtained at your last sync; sync again to update"));
		if (observed > 0) counts.add(note(observed + " of " + catalog.roster.size() + " pets checked"));
		counts.revalidate();
		counts.repaint();
		return observed;
	}

	private JComponent countCell(String number, String label) {
		StackPanel cell = new StackPanel(1) {
			@Override public Dimension getPreferredSize() { return new Dimension(48, heightForWidth(48)); }
		};
		cell.add(title(number));
		cell.add(note(label));
		return cell;
	}

	private void album() {
		body.add(title("Pet album"));
		totals = new StackPanel(3);
		body.add(new Card(ui, "Your collection").addAll(totals));
		updateTotals(totals);

		SearchField search = new SearchField(ui, "Find a pet…", value -> { query = value; updateResults(); });
		search.setName("friends-search");
		search.getAccessibleContext().setAccessibleName("Search pets");
		search.setText(query);
		body.add(search);
		List<String> categories = new ArrayList<>();
		categories.add("");
		categories.addAll(catalog.categories.keySet());
		RDropdown<String> group = new RDropdown<>(ui, "Pet category", categories, key -> catalog.categories.getOrDefault(key, "All pets"),
			value -> { category = value; updateResults(); });
		group.setName("friends-category");
		group.restore(category);
		RDropdown<Status> statuses = new RDropdown<>(ui, "Collection status", List.of(Status.values()), value -> value.label,
			value -> { filter = value; updateResults(); });
		statuses.setName("friends-status-filter");
		statuses.restore(filter);
		ColumnsPanel filters = new ColumnsPanel(2, 4);
		filters.add(group);
		filters.add(statuses);
		body.add(filters);
		body.add(button("friends-album-wishlist", "Wishlist (" + wishlist.size() + ")", () -> open(View.WISHLIST)));
		results = new StackPanel(4);
		body.add(results);
		updateResults();
		body.add(note("Unknown means no current collection observation for that pet."));
		body.add(button("friends-capture", "Account Capture", () -> context.navigate(RouteId.CAPTURE)));
	}

	private void updateResults() {
		if (results == null) return;
		String text = query.trim().toLowerCase(Locale.ROOT);
		List<Pet> matches = new ArrayList<>();
		for (Pet pet : catalog.roster) {
			if (pet.name.toLowerCase(Locale.ROOT).contains(text) && (category.isEmpty() || pet.category.equals(category))
				&& (filter == Status.ALL || filter == status(evidence(pet.key)))) matches.add(pet);
		}
		results.removeAll();
		results.add(note(matches.size() + (matches.size() == 1 ? " pet" : " pets")));
		if (matches.isEmpty()) results.add(note("No friends match those filters. Try a different search."));
		else results.add(grid(matches));
		results.revalidate();
		results.repaint();
	}

	private JComponent grid(List<Pet> pets) {
		Card journal = new Card(ui, null);
		for (Pet pet : pets) {
			StackPanel text = new StackPanel(2);
			RButton open = button("friends-open-" + pet.key, pet.name, () -> open(View.PET, pet.key));
			open.getAccessibleContext().setAccessibleDescription(pet.type + " · " + statusLabel(evidence(pet.key)));
			text.add(open);
			String state = statusLabel(evidence(pet.key)) + (pet.key.equals(hunt) ? " · Hunting" : "");
			text.add(note(state));
			RButton pin = button("friends-pin-" + pet.key, wishlist.contains(pet.key) ? "-" : "+",
				() -> togglePin(pet, "friends-pin-" + pet.key));
			pin.getAccessibleContext().setAccessibleName(wishlist.contains(pet.key) ? "Remove " + pet.name + " from wishlist" : "Save " + pet.name + " to wishlist");
			pin.setToolTipText(pin.getAccessibleContext().getAccessibleName());
			pin.setSelected(wishlist.contains(pet.key));
			pin.setEnabled(scope.signedIn());
			JComponent row = new PetRow(sprite(pet.key, 35), text, pin);
			journal.add(row);
		}
		return journal;
	}

	private void wishlist() {
		body.add(title("Wishlist"));
		if (wishlist.isEmpty()) body.add(new Card(ui, null).addAll(note("Your wishlist is empty.")));
		else {
			List<Pet> pinned = new ArrayList<>();
			for (String key : wishlist) pinned.add(catalog.pet(key));
			body.add(grid(pinned));
		}
		body.add(button("friends-wishlist-album", "Browse the pet album", () -> open(View.ALBUM)));
	}

	private void arrivals() {
		body.add(title("Observed pets"));
		List<Pet> observed = new ArrayList<>();
		for (Pet pet : catalog.roster) if (status(evidence(pet.key)) == Status.OBTAINED
			|| (evidence(pet.key).status() == EvidenceStatus.STALE && evidence(pet.key).value() == Ownership.OBTAINED)) observed.add(pet);
		if (observed.isEmpty()) body.add(note("No observed pet unlocks. Sync your Collection Log to check."));
		else body.add(grid(observed));
		body.add(note("Collection observations are not acquisition dates."));
		body.add(button("friends-arrivals-album", "Browse all pets", () -> open(View.ALBUM)));
	}

	private void hunt() {
		body.add(title(hunt == null ? "Hunt" : "Active hunt"));
		if (hunt == null) {
			Card empty = new Card(ui, "No active hunt yet");
			empty.addAll(sprite("rocky", 52), note("Pick a pet and make it your active hunt."),
				button("friends-explore-pets", "Explore pets", () -> open(View.ALBUM)),
				button("friends-hunt-wishlist", "Open wishlist", () -> open(View.WISHLIST)));
			body.add(empty);
			return;
		}
		Pet pet = catalog.pet(hunt);
		body.add(profile(pet));
		body.add(huntEvidence(pet));
		body.add(methods(pet));
		body.add(button("friends-manage-hunt", "Manage hunt", () -> open(View.PET, pet.key)));
	}

	private void pet(Pet pet) {
		body.add(profile(pet));
		Evidence<Ownership> result = evidence(pet.key);
		Card collection = new Card(ui, "Collection status");
		collection.add(title(statusLabel(result)));
		if (result.source() != null) collection.add(note(result.source()));
		else collection.add(note(status(result) == Status.UNMAPPED ? "Individual row unavailable" : "No individual collection observation"));
		if (result.status() == EvidenceStatus.STALE)
			collection.add(note("Last observed " + result.observedAt()));
		RButton pin = button("friends-detail-pin", wishlist.contains(pet.key) ? "Remove from wishlist" : "Save to wishlist",
			() -> togglePin(pet, "friends-detail-pin"));
		pin.setEnabled(scope.signedIn());
		collection.add(pin);
		if (pet.key.equals(hunt)) {
			collection.add(button("friends-stop", "Stop active hunt", () -> { hunt = null; saveIntent(); refresh("friends-start"); }));
			collection.add(button("friends-view-active", "View active hunt", () -> open(View.HUNT)));
		} else if (status(result) != Status.OBTAINED) {
			RButton start = button("friends-start", "Start hunting for this pet", () -> {
				if (scope.signedIn() && status(evidence(pet.key)) != Status.OBTAINED) { hunt = pet.key; saveIntent(); refresh("friends-stop"); }
			});
			start.setEnabled(scope.signedIn());
			collection.add(start);
		}
		body.add(collection);
		body.add(huntEvidence(pet));
		body.add(button("friends-methods", "See hunting methods", () -> open(View.METHODS, pet.key)));
	}

	private JComponent profile(Pet pet) {
		return new Card(ui, null).addAll(portrait(sprite(pet.key, 54), pet.name,
			pet.type + " pet" + (pet.key.equals(hunt) ? " · Active hunt" : ""), 54, 54));
	}

	private String summaryChance(Pet pet) {
		var progress = PetHuntEvidence.progress(context.snapshot(), pet.key);
		if (pet.links.isEmpty()) return progress.chance().isPresent()
			? percentage(progress.chance().getAsDouble()) + " across recorded attempts" : "Eligible attempt odds unknown";
		int id = catalog.spriteId(pet.key);
		var seen = new java.util.HashSet<String>();
		double logNone = 0;
		for (EncounterLink link : pet.links) {
			String key = context.registry().encounter(link.key).map(e -> e.kcKey()).orElse(null);
			var odds = DropOdds.forPetAccount(context, link.key, id);
			if (key == null || !seen.add(key) || odds.isEmpty() || !Double.isFinite(odds.get().probability))
				return "Combined odds unknown · see source details";
			logNone += Math.log1p(-odds.get().probability);
		}
		return percentage(Math.max(0, -Math.expm1(logNone))) + " across verified eligible KC";
	}

	private Card huntEvidence(Pet pet) {
		Card card = new Card(ui, "Hunt evidence");
		int id = catalog.spriteId(pet.key);
		boolean squirrel = PetHuntEvidence.SQUIRREL.equals(pet.key);
		var progress = PetHuntEvidence.progress(context.snapshot(), pet.key);
		String chance = unknownChance();
		if (progress.observed) {
			if (squirrel) {
				card.add(note("Saved Ræun course · " + number(progress.recorded) + " completed laps"));
			} else {
				card.add(note("Rate coverage · " + number(progress.rated) + " of " + number(progress.recorded) + " recorded attempts"));
			}
			if (progress.chance().isPresent()) chance = percentage(progress.chance().getAsDouble());
		} else if (pet.links.isEmpty()) {
			card.add(note(squirrel ? "Saved Ræun lap history · Unknown" : "Verified roll history · Unknown"));
		}
		if (squirrel) {
			card.add(huntLabel(() -> {
				var laps = PetHuntEvidence.liveLaps(scope, context.activityFeed().view());
				return "Live Ræun course · " + (laps.isPresent() ? number(laps.getAsLong()) + " completed laps" : "Unknown");
			}));
			card.add(note("Ræun pet rate · Unknown"));
		}
		card.add(note("Chance by recorded eligible attempts"));
		if (pet.links.size() > 1) card.add(huntLabel(() -> summaryChance(pet)));
		if (pet.links.isEmpty() || progress.observed) card.add(note(chance));
		for (EncounterLink link : pet.links) {
			card.add(huntLabel(() -> link.name + " · " + DropOdds.forPetAccount(context, link.key, id)
				.map(result -> result.byKc + " · next " + result.nextEligible).orElse("Unknown · eligible KC or rate unavailable")));
		}
		return card.addAll(button("friends-help", "About hunt evidence", () -> open(View.HELP)));
	}

	private static String unknownChance() { return "Unknown · eligible attempts or rates unavailable"; }

	private static String percentage(double chance) {
		if (chance >= 0.99995) return ">99.99%";
		if (chance > 0 && chance < 0.000001) return "<0.0001%";
		return String.format(Locale.ROOT, "%.4f%%", chance * 100);
	}

	private TextBlock huntLabel(Supplier<String> value) {
		TextBlock label = note(value.get());
		huntLabels.put(label, value);
		return label;
	}

	private void help() {
		body.add(new Card(ui, "Hunt evidence").addAll(
			note("Collection status, recorded attempt odds and the next-roll rate are separate evidence."),
			note("Odds cover the recorded attempts shown. Skilling rates use the level at each action. Boss odds use eligible official KC."),
			note("Live and saved Ræun counts may overlap. Each count is shown separately."),
			button("friends-close-help", "Close", this::localBack)));
	}

	private void methodsPage(Pet pet) {
		body.add(title("Hunting methods"));
		body.add(profile(pet));
		body.add(methods(pet));
	}

	private Card methods(Pet pet) {
		Card where = new Card(ui, "Where to look");
		where.add(note("Source: " + pet.source));
		if (pet.methods == null) {
			for (EncounterLink link : pet.links) {
				StackPanel details = new StackPanel(3);
				details.add(note(link.condition.isEmpty() ? "Roll conditions unavailable." : link.condition));
				int itemId = catalog.spriteId(pet.key);
                details.add(huntLabel(() -> {
                    var row = com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions.progress(context, link.key)
                        .stream().filter(drop -> drop.drop.itemId() == itemId).findFirst();
                    return row.map(drop -> "Base rate · " + drop.drop.rateText()).orElse("Base rate unknown");
                }));
                details.add(huntLabel(() -> com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions.progress(context, link.key)
                    .stream().filter(drop -> drop.drop.itemId() == itemId && drop.observed().isPresent()).findFirst()
                    .map(drop -> drop.recordedLabel() + " · " + drop.logLabel()).orElse("Acquisition quantity unknown")));
                details.add(button("friends-chronicle-" + link.key, "Open Boss Chronicle",
                    () -> context.navigate(RouteId.CHRONICLE, RouteRequest.Param.ENCOUNTER_DROPS, link.key)));
				Expandable e = new Expandable(ui, link.name, details);
				e.setName("friends-source-" + link.key);
				where.add(e);
			}
		} else {
			for (Method option : pet.methods.options) {
				StackPanel details = new StackPanel(3);
				details.add(note("Where / how · " + option.place));
				details.add(note("Base drop rate · 1 / " + number(option.base)));
				if (option.listed != null) details.add(note("Archived example per eligible roll · 1 / " + number(option.listed)));
				details.add(huntLabel(() -> "Account access · "
					+ PetHuntEvidence.access(context.snapshot(), pet.key, option.name)));
				details.add(huntLabel(() -> "Next eligible roll rate · "
					+ PetHuntEvidence.nextRate(context.snapshot(), pet.key, option.name)));
				addWiki(details, pet.methods.wiki, pet.name);
				Expandable e = new Expandable(ui, option.name + " · " + option.requirement, details);
				e.setName("friends-method-" + option.name);
				where.add(e);
			}
		}
		if (PetHuntEvidence.SQUIRREL.equals(pet.key)) where.add(note("Prison of Ræun · Completed laps · Rate unknown"));
		return where;
	}

	private void companions() {
		body.add(title("Companions"));
		body.add(companion("cat", "Cats", "Death runes", "Civilian", "West Ardougne", "Eligible adult cat",
			"Ardougne Easy Diary", "Civilian"));
		body.add(companion("dog", "Dogs", "Blood runes", "Mysterious Stranger", "Ver Sinhaza",
			"Adult dog · A Ruff Situation", "Morytania Medium Diary", "Mysterious_Stranger_(dog)"));
		body.add(note("Acquisition, growth and trade tracking await native validation."));
	}

	private Card companion(String key, String name, String runes, String trader, String place,
		String requirement, String diary, String wiki) {
		Card card = new Card(ui, null).addAll(portrait(sprite(key, 43), name, runes + " trade", 43, 43));
		StackPanel trade = new StackPanel(3);
		String resource = runes.toLowerCase(Locale.ROOT);
		trade.add(note("Trader · " + trader + " · " + place));
		trade.add(note("Requires · " + requirement));
		trade.add(note("Standard trade · 100 " + resource));
		trade.add(note(diary + " · 200 " + resource));
		addWiki(trade, wiki, trader);
		Expandable e = new Expandable(ui, "Trade details", trade);
		e.setName("friends-trade-" + key);
		card.add(e);
		return card;
	}

	private void addWiki(StackPanel container, String slug, String subject) {
		URI link = URI.create("https://oldschool.runescape.wiki/w/" + slug);
		TextBlock fallback = note(link.toString());
		fallback.setVisible(false);
		RButton source = button("friends-wiki", "OSRS Wiki · " + subject, () -> {
			if (!ui.assets().openLink(link)) {
				fallback.setVisible(true);
				container.revalidate();
			}
		});
		source.setToolTipText(link.toString());
		container.add(source);
		container.add(fallback);
	}

	private void togglePin(Pet pet, String focus) {
		if (!scope.signedIn()) return;
		if (!wishlist.remove(pet.key)) wishlist.add(pet.key);
		saveIntent();
		refresh(focus);
	}

	private void saveIntent() {
		if (currentScope()) context.friendsPreferences().save(scope, wishlist, hunt);
	}

	private static String number(long value) { return NumberFormat.getIntegerInstance(Locale.US).format(value); }
	private TextBlock title(String text) { return new TextBlock(ui, text, FontRole.TITLE, Tone.TEXT); }
	private TextBlock note(String text) { return new TextBlock(ui, text, FontRole.SMALL, Tone.MUTED); }

	private RButton button(String id, String label, Runnable action) {
		RButton button = new RButton(ui, label);
		button.setName(id);
		button.addActionListener(event -> { if (currentScope()) action.run(); });
		button.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "activate");
		button.getActionMap().put("activate", new AbstractAction() {
			@Override public void actionPerformed(ActionEvent event) { button.doClick(0); }
		});
		return button;
	}

	private JLabel sprite(String key, int size) {
		Pet pet = catalog.pet(key);
		return picture(pet == null ? key : pet.name, catalog.image(context.assets(), key), size, size);
	}

	private JLabel picture(String label, BufferedImage image, int width, int height) {
		JLabel picture = new JLabel(image == null ? "?" : "", SwingConstants.CENTER);
		picture.getAccessibleContext().setAccessibleName(image == null ? R02Assets.fallbackLabel(label) + " (image unavailable)" : label);
		picture.setToolTipText(label);
		picture.setForeground(ui.palette().muted);
		picture.setPreferredSize(new Dimension(width, height));
		if (image != null) {
			double factor = Math.min(width / (double) image.getWidth(), height / (double) image.getHeight());
			picture.setIcon(new ImageIcon(image.getScaledInstance(Math.max(1, (int) (image.getWidth() * factor)),
				Math.max(1, (int) (image.getHeight() * factor)), java.awt.Image.SCALE_SMOOTH)));
		}
		return picture;
	}

	private JComponent portrait(JLabel image, String title, String note, int width, int height) {
		StackPanel text = new StackPanel(2);
		text.add(title(title));
		text.add(note(note));
		return new ImageRow(image, text, width, height);
	}

	private void open(View target) { open(target, null); }
	private void open(View target, String key) {
		if (target == view && Objects.equals(key, petKey)) return;
		history.push(new Location(view, petKey, position(), focusedName()));
		view = target;
		petKey = key;
		render();
		changed.run();
		restore(new Point(), target == View.HELP ? "friends-close-help" : null);
	}

	private void refresh() { refresh(focusedName()); }
	private void refresh(String focus) {
		Point position = position();
		render();
		restore(position, focus);
	}

	@Override public boolean hasLocalBack() { return !history.isEmpty(); }
	@Override public void localBack() {
		if (!currentScope() || history.isEmpty()) return;
		Location previous = history.pop();
		view = previous.view;
		petKey = previous.petKey;
		render();
		changed.run();
		restore(previous.scroll, previous.focus);
	}

	@Override public void setLocalBackListener(Runnable listener) { changed = listener; }

	private JViewport viewport() { return (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this); }
	private Point position() {
		JViewport viewport = viewport();
		return viewport == null ? new Point() : viewport.getViewPosition();
	}

	private String focusedName() {
		Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
		return focus != null && SwingUtilities.isDescendingFrom(focus, this) ? focus.getName() : null;
	}

	private void restore(Point scroll, String focus) {
		View expected = view;
		String key = petKey;
		SwingUtilities.invokeLater(() -> {
			if (!currentScope() || view != expected || !Objects.equals(petKey, key)) return;
			JViewport viewport = viewport();
			if (viewport != null) {
				viewport.validate();
				viewport.setViewPosition(scroll);
			}
			JComponent control = focus == null ? null : find(this, focus);
			if (control != null) control.requestFocusInWindow();
		});
	}

	private static JComponent find(Container root, String name) {
		for (Component child : root.getComponents()) if (child instanceof JComponent && child.isVisible()) {
			if (name.equals(child.getName())) return (JComponent) child;
			JComponent nested = find((JComponent) child, name);
			if (nested != null) return nested;
		}
		return null;
	}

	private static final class Location {
		final View view;
		final String petKey, focus;
		final Point scroll;
		Location(View view, String petKey, Point scroll, String focus) {
			this.view = view;
			this.petKey = petKey;
			this.scroll = scroll;
			this.focus = focus;
		}
	}

	/** One compact journal entry: sprite, name/status, a single wishlist action. */
	private static final class PetRow extends JPanel implements HeightForWidth {
		private final JComponent icon, copy, pin;
		private static final int ICON = 35, PIN = 30, GAP = 4;
		PetRow(JComponent icon, JComponent copy, JComponent pin) {
			super(null); this.icon = icon; this.copy = copy; this.pin = pin;
			setOpaque(false); add(icon); add(copy); add(pin);
		}
		private int copyWidth(int width) { return Math.max(1, width - ICON - PIN - 2 * GAP); }
		@Override public int heightForWidth(int width) {
			return Math.max(ICON, Math.max(StackLayout.heightFor(copy, copyWidth(width)), StackLayout.heightFor(pin, PIN))) + 4;
		}
		@Override public Dimension getPreferredSize() { return new Dimension(185, heightForWidth(185)); }
		@Override public void doLayout() {
			int h = getHeight(), w = getWidth(), ch = StackLayout.heightFor(copy, copyWidth(w)), ph = StackLayout.heightFor(pin, PIN);
			icon.setBounds(0, (h - ICON) / 2, ICON, ICON);
			copy.setBounds(ICON + GAP, (h - ch) / 2, copyWidth(w), ch);
			pin.setBounds(w - PIN, (h - ph) / 2, PIN, ph);
		}
		@Override protected void paintComponent(java.awt.Graphics g) {
			super.paintComponent(g);
			g.setColor(new java.awt.Color(0x75664e));
			g.drawLine(0, getHeight() - 1, getWidth() - 1, getHeight() - 1);
		}
	}

	private static final class ImageRow extends JPanel implements HeightForWidth {
		private final JComponent image, text;
		private final int width, height;

		ImageRow(JComponent image, JComponent text, int width, int height) {
			super(null);
			this.image = image;
			this.text = text;
			this.width = width;
			this.height = height;
			setOpaque(false);
			add(image);
			add(text);
		}

		@Override public int heightForWidth(int available) {
			return Math.max(height, StackLayout.heightFor(text, Math.max(1, available - width - 5)));
		}

		@Override public void doLayout() {
			image.setBounds(0, Math.max(0, (getHeight() - height) / 2), width, height);
			text.setBounds(width + 5, 0, Math.max(1, getWidth() - width - 5), getHeight());
		}
	}
}
