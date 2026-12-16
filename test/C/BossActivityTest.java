package gg.feral.burrow.core.activity;

import java.util.List;
import java.util.Map;

/** ACT-BOSS-01: a boss kill is a Current Activity trip, for every catalogue encounter. Simulated observations only. */
public final class BossActivityTest {
	private static void require(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	private static String row(CurrentActivitySnapshot snap, String label) {
		for (CurrentActivityText.Row r : CurrentActivityText.of(snap).rows()) if (r.label().equals(label)) return r.value();
		return null;
	}

	public static void main(String[] args) {
		brutus();
		everyEncounter();
		notBosses();
		isolationAndSlayer();
		System.out.println("BossActivityTest passed: " + Bosses.all().size() + " encounters");
	}

	/** The live report: one Brutus kill with its count, duration and loot. */
	private static void brutus() {
		ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
		Object a = new Object();
		engine.bind(a, 0);
		engine.observe(a, new Observation.XpFeed(0, true, ""));
		require(engine.snapshot(a).activityId() == null || engine.snapshot(a).activityId().isEmpty(), "idle before the kill");
		for (int t = 1; t < 60; t++) engine.observe(a, new Observation.XpGain(t, "x" + t, "Attack", 40, 1_000_000 + 40L * t));
		require(!"boss:brutus".equals(engine.snapshot(a).activityId()), "combat XP alone never starts a boss trip");
		require(engine.observe(a, new Observation.Chat(60, "m1", "Your Brutus kill count is: <col=ff0000>5</col>.")), "kc accepted");
		engine.observe(a, new Observation.Chat(60, "m2", "Fight duration: <col=ff0000>1:23.40</col>. Personal best: 1:01.20."));
		engine.observe(a, new Observation.Loot(62, "Brutus", Map.of(33124, 1, 995, 2000), Map.of(33124, "Beef", 995, "Coins")));
		CurrentActivitySnapshot snap = engine.snapshot(a);
		require("boss:brutus".equals(snap.activityId()), "Brutus trip started by one kill: " + snap.activityId());
		require(snap.state() == ActivitySession.State.ACTIVE, "active after the kill");
		require("1".equals(row(snap, "Kills")), "one kill: " + row(snap, "Kills"));
		require("5".equals(row(snap, BossAdapter.KILL_COUNT)), "game kill count");
		require("1:23.40".equals(row(snap, BossAdapter.LAST_KILL)), "fight duration: " + row(snap, BossAdapter.LAST_KILL));
		require("1:01.20".equals(row(snap, BossAdapter.PERSONAL_BEST)), "personal best");
		require(snap.lootQuantity(995) == 2000, "loot kept");
		require(snap.rares().stream().anyMatch(r -> r.itemId() == 33124 && r.count() == 1), "pet drop counted once");
		// The same chat line delivered twice is one kill.
		require(!engine.observe(a, new Observation.Chat(61, "m1", "Your Brutus kill count is: 5.")), "duplicate refused");
		engine.observe(a, new Observation.Chat(62, "new-id-same-kc", "Your Brutus kill count is: 5."));
		require("1".equals(row(engine.snapshot(a), "Kills")), "no duplicate kill");
		require(engine.bossKills(a).getOrDefault("brutus", 0L) == 1, "session receipt also counts once");
		engine.observe(a, new Observation.XpGain(125, "brutus-hit", "Ranged", 200, -1, "brutus"));
		engine.observe(a, new Observation.XpGain(126, "unrelated-hit", "Ranged", 500, -1, "scurrius"));
		require(engine.snapshot(a).xp().skills().stream().anyMatch(x -> "Ranged".equals(x.skill())
			&& x.activityXp().value() == 200), "attributed ranged XP matches the target witness");
		engine.observe(a, new Observation.Chat(140, "m3", "Your Brutus kill count is: 6."));
		engine.observe(a, new Observation.Chat(140, "m4", "Fight duration: 0:58.80 (new personal best)."));
		snap = engine.snapshot(a);
		require("2".equals(row(snap, "Kills")) && "6".equals(row(snap, BossAdapter.KILL_COUNT)), "second kill");
		require("0:58.80".equals(row(snap, BossAdapter.PERSONAL_BEST)), "new personal best");
		// Loot from another creature long after the kill does not belong to the trip.
		engine.observe(a, new Observation.Loot(400, "Cow", Map.of(2132, 1), Map.of()));
		require(engine.snapshot(a).lootQuantity(2132) == 0, "unrelated NPC loot must stay outside the boss trip");
	}

	/** Every encounter starts its own trip from its own count line (or demi-boss loot), and nothing else's. */
	private static void everyEncounter() {
		require(Bosses.all().size() == 60, "60 encounters");
		for (Bosses.Spec spec : Bosses.all().values()) {
			for (String name : spec.gameNames) {
				ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
				Object a = new Object();
				engine.bind(a, 0);
				if (spec.lootOnly) {
					engine.observe(a, new Observation.Loot(5, titleCase(name), Map.of(995, 10), Map.of()));
				} else {
					String unit = "Chests".equals(spec.unit) ? "chest" : "kill";
					engine.observe(a, new Observation.Chat(5, "k", "Your " + titleCase(name) + " " + unit + " count is: 12."));
				}
				CurrentActivitySnapshot snap = engine.snapshot(a);
				require(("boss:" + spec.key).equals(snap.activityId()), spec.key + " via '" + name + "': " + snap.activityId());
				System.out.println("MATRIX|current-activity|" + spec.key + "|PASS|" + (spec.lootOnly ? "own NPC loot '" : "count line '")
					+ name + "' starts the trip and counts one " + spec.unit.toLowerCase(java.util.Locale.ROOT).replaceAll("s$", ""));
				require("1".equals(row(snap, spec.unit)), spec.key + " counts one");
				if (!spec.lootOnly) require(Bosses.killed("Your " + titleCase(name) + " " + ("Chests".equals(spec.unit) ? "chest" : "kill")
					+ " count is: 12.") == spec, spec.key + " kill line resolves");
			}
		}
		// "The" is optional in the game's wording.
		require(Bosses.byGameName("Leviathan") == Bosses.all().get("the-leviathan"), "Leviathan");
		require(Bosses.byGameName("The Hueycoatl") == Bosses.all().get("hueycoatl"), "The Hueycoatl");
		require(Bosses.byGameName("Kree'Arra") == Bosses.all().get("kree-arra"), "Kree'Arra case");
	}

	private static void notBosses() {
		ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
		Object a = new Object();
		engine.bind(a, 0);
		engine.observe(a, new Observation.Chat(5, "a", "Your Lunar Chest count is: 4."));
		engine.observe(a, new Observation.Chat(6, "b", "Your Tempoross kill count is: 4."));
		engine.observe(a, new Observation.Loot(7, "Goblin", Map.of(526, 1), Map.of()));
		String id = engine.snapshot(a).activityId();
		require(id == null || !id.startsWith("boss:"), "no boss from other counts or plain monsters: " + id);
		require(Bosses.killed("Your Tormented Demon kill count is: 3.") == null, "demi-bosses are loot-only");
	}

	private static void isolationAndSlayer() {
		ActivityEngine engine = new ActivityEngine(Activities.all(Activities.Animations.NONE));
		Object a = new Object(), b = new Object();
		engine.bind(a, 0);
		engine.observe(a, new Observation.Chat(5, "k", "Your Cerberus kill count is: 40."));
		require("boss:cerberus".equals(engine.snapshot(a).activityId()), "cerberus");
		// Slayer task counts arriving with each kill must not take the trip over.
		for (int i = 0; i < 4; i++) {
			engine.observe(a, new Observation.Var(10 + i * 40, true, 394, 20 - i));
			engine.observe(a, new Observation.Chat(10 + i * 40, "k" + i, "Your Cerberus kill count is: " + (41 + i) + "."));
		}
		require("boss:cerberus".equals(engine.snapshot(a).activityId()), "on-task boss stays a boss trip");
		List<CurrentActivitySnapshot> ended = engine.clear(a);
		require(!ended.isEmpty(), "trip ends with the login");
		engine.bind(b, 500);
		String id = engine.snapshot(b).activityId();
		require(id == null || id.isEmpty() || !id.startsWith("boss:"), "another account starts idle");
		require(!engine.observe(a, new Observation.Chat(501, "late", "Your Cerberus kill count is: 45.")), "late event from old scope");
	}

	private static String titleCase(String lower) {
		StringBuilder out = new StringBuilder();
		for (String w : lower.split(" ")) {
			if (out.length() > 0) out.append(' ');
			out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return out.toString();
	}
}
