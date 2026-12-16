package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.shared.DropPreferences;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ChronicleDropTest {
	private static int checks;
	private static void check(boolean pass) {
		if (!pass) throw new AssertionError("check " + (checks + 1));
		checks++;
	}

	public static void main(String[] args) {
		var result = BurrowDropOdds.byKills("zulrah", null, 100).orElseThrow();
		check(result.keys.size() == 8);
		var full = result.targets.describe(Set.copyOf(result.keys), false);
		check(full.get(0).endsWith("58.2%"));
		check(full.get(1).endsWith("41.8%"));
		check(full.get(2).endsWith("0.8701"));
		check(full.get(3).endsWith("0.8680%"));
		var pair = Set.copyOf(result.keys.subList(0, 2));
		var any = result.targets.describe(pair, false);
		var all = result.targets.describe(pair, true);
		check(any.subList(5, 9).equals(List.of("50% · 178", "75% · 355", "90% · 589", "95% · 767")));
		check(all.subList(5, 9).equals(List.of("50% · 629", "75% · 1,029", "90% · 1,520", "95% · 1,882")));
		check(all.get(0).endsWith("3.1%"));
		check(all.subList(1, 4).equals(any.subList(1, 4)));
		var zero = BurrowDropOdds.byKills("zulrah", null, 0).orElseThrow().targets.describe(pair, true);
		check(zero.get(0).endsWith("0.0%") && zero.get(2).endsWith("0.0000"));
		check(zero.get(3).equals(any.get(3)));
		check(BurrowDropOdds.byKills("zulrah", null, -1).isEmpty());
		check(BurrowDropOdds.byKills("scurrius", null, 42).isEmpty());
		check(BurrowDropOdds.byKills("kraken", null, 42).isEmpty());
		var crazy = BurrowDropOdds.byKills("crazy-archaeologist", 11929, 132).orElseThrow();
		check(Math.abs(crazy.probability - (1 - Math.pow(255.0 / 256, 132))) < 1e-12);
		check(crazy.byKc.contains("132 eligible KC") && crazy.eligibleRollRate.equals("1/256"));
		check(BurrowDropOdds.byKills("crazy-archaeologist", null, 132).orElseThrow().keys.size() == 3);
		check(BurrowDropOdds.byKills("chaos-elemental", 11995, 100).isPresent());
		check(BurrowDropOdds.byKills("chaos-fanatic", 11995, 100).isPresent());
		check(BurrowDropOdds.byKills("hueycoatl", 30152, 100).isEmpty());
		check(BurrowDropOdds.byKills("scurrius", 28801, 100).isEmpty());
		check(BurrowDropOdds.byKills("venenatis", 13177, 100).isEmpty());
		check(BurrowDropOdds.byKills("kraken", 12655, 42).orElseThrow().targets == null);
		check(BurrowDropOdds.byKills("zulrah", 12922, 42).orElseThrow().targets == null);
		var vorkath = BurrowDropOdds.byKills("vorkath", null, 50).orElseThrow();
		check(vorkath.keys.size() == 5);
		try { vorkath.targets.describe(pair, true); throw new AssertionError(); }
		catch (IllegalArgumentException expected) { checks++; }

		Map<String, String> file = new HashMap<>();
		DropPreferences prefs = new DropPreferences(file::get, file::put);
		var a = AccountScope.of("live-aaaaaaaaaaaa", 1);
		var b = AccountScope.of("live-bbbbbbbbbbbb", 2);
		prefs.mode(a, "zulrah", true);
		for (String key : pair) prefs.toggle(a, key);
		prefs.toggle(AccountScope.signedOut(2), vorkath.keys.get(0));
		prefs.mode(AccountScope.of("A", 1), "zulrah", true);
		check(file.size() == 1);
		var copy = new HashMap<>(file);
		var reopened = new DropPreferences(copy::get, copy::put);
		var relog = AccountScope.of(a.account(), 3);
		check(Set.copyOf(reopened.selected(relog)).equals(pair));
		check(reopened.all(relog, "zulrah") && !reopened.all(relog, "vorkath"));
		check(reopened.selected(b).isEmpty() && !reopened.all(b, "zulrah"));
		reopened.toggle(relog, result.keys.get(0));
		check(reopened.selected(relog).equals(List.of(result.keys.get(1))));
		System.out.println("Chronicle drop checks passed: " + checks);
	}
}
