package gg.feral.burrow.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Boss Chronicle Combat Achievement reference. Raids stay out. Bosses with a known in-game roster
 * list every task, including kill-count tasks, so a shorter count is never presented as the whole
 * list. That set is the reverse batch plus Boss Batch 01. Other bosses still omit kill-count tasks.
 * Requirements are short restatements and tips are written for Burrow from the linked OSRS Wiki page.
 * A task with no checked tip shows its requirement only. Pure Java; this class does not claim a task is complete.
 */
public final class CombatTaskGuide {
    private CombatTaskGuide() {}

    public static final class Task {
	private final String boss;
	private final String tier;
	private final String type;
	private final String name;
	private final String requirement;
	private final String tip;
	private final String source;
	public String boss() { return boss; }
	public String tier() { return tier; }
	public String type() { return type; }
	public String name() { return name; }
	public String requirement() { return requirement; }
	public String tip() { return tip; }
	public String source() { return source; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Task)) return false;
		Task o = (Task) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(tier, o.tier) && java.util.Objects.equals(type, o.type) && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(requirement, o.requirement) && java.util.Objects.equals(tip, o.tip) && java.util.Objects.equals(source, o.source);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, tier, type, name, requirement, tip, source); }
	@Override public String toString() { return "Task[" + "boss=" + boss + ", " + "tier=" + tier + ", " + "type=" + type + ", " + "name=" + name + ", " + "requirement=" + requirement + ", " + "tip=" + tip + ", " + "source=" + source + "]"; }

        public Task(String boss, String tier, String type, String name, String requirement, String tip, String source) {
            Objects.requireNonNull(type);Objects.requireNonNull(tip);
            if(!strategyTipAllowed(type))tip=""; // Preserve the reference/criteria, suppress speed/volume filler.
		this.boss = boss;
		this.tier = tier;
		this.type = type;
		this.name = name;
		this.requirement = requirement;
		this.tip = tip;
		this.source = source;
	}
        public boolean hasTip() { return !tip.isEmpty(); }
    }

    /** Owner policy applies to both legacy references and later approved research. */
    public static boolean strategyTipAllowed(String type) {
        String key=Objects.requireNonNull(type).toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");
        return !key.equals("speed") && !key.equals("killcount");
    }

    /** The in-game task list has one Moons of Peril entry; every Moon shows the shared tasks plus its own. */
    private static final Set<String> MOONS = Set.of("Blood Moon", "Blue Moon", "Eclipse Moon");
    private static final String SHARED_MOON = "Blood Moon";
    private static final List<String> TIERS = List.of("Easy", "Medium", "Hard", "Elite", "Master", "Grandmaster");
    private static final Map<String, List<Task>> BY_BOSS = load();

    private static Map<String, List<Task>> load() {
        Map<String, List<Task>> out = new LinkedHashMap<>();
        try (InputStream in = CombatTaskGuide.class.getResourceAsStream("combat-tasks.tsv")) {
            if (in == null) throw new IOException("combat-tasks.tsv");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList))) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t", -1);
                if (f.length != 7) throw new IllegalStateException("Bad combat task row: " + line);
                if (!TIERS.contains(f[1])) throw new IllegalStateException("Bad tier: " + line);
                out.computeIfAbsent(f[0], k -> new ArrayList<>()).add(new Task(f[0], f[1], f[2], f[3], f[4], f[5], f[6]));
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        for (var tasks : out.values()) tasks.sort(Comparator.comparingInt(t -> TIERS.indexOf(t.tier())));
        return Map.copyOf(out);
    }

    /**
     * How many in-game tasks a Chronicle boss is covering.
     * {@code inGame} is the authoritative roster size when it is known. {@code label} says whether {@code listed}
     * is that full roster.
     */
    public static final class Coverage {
	private final String boss;
	private final int listed;
	private final int inGame;
	private final String label;
	public String boss() { return boss; }
	public int listed() { return listed; }
	public int inGame() { return inGame; }
	public String label() { return label; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Coverage)) return false;
		Coverage o = (Coverage) other;
		return java.util.Objects.equals(boss, o.boss) && listed == o.listed && inGame == o.inGame && java.util.Objects.equals(label, o.label);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, listed, inGame, label); }
	@Override public String toString() { return "Coverage[" + "boss=" + boss + ", " + "listed=" + listed + ", " + "inGame=" + inGame + ", " + "label=" + label + "]"; }

        public Coverage(String boss, int listed, int inGame, String label) {
            if (listed < 0 || inGame < 1) throw new IllegalArgumentException("coverage");
            Objects.requireNonNull(label);
		this.boss = boss;
		this.listed = listed;
		this.inGame = inGame;
		this.label = label;
	}
        public boolean fullRoster() { return listed == inGame; }
    }

    /** Wiki Combat Achievements pages, read 2026-11-10. Bosses absent from this map still report only their listed tasks. */
    public static final int ZULRAH_INGAME_ROSTER = 9;
    public static final int VORKATH_INGAME_ROSTER = 11;
    public static final int YAMA_INGAME_ROSTER = 11;
    public static final int VETION_INGAME_ROSTER = 2;
    public static final int VENENATIS_INGAME_ROSTER = 2;
    private static final Map<String, Integer> IN_GAME_ROSTER = Map.of(
        "Zulrah", ZULRAH_INGAME_ROSTER,
        "Vorkath", VORKATH_INGAME_ROSTER,
        "Yama", YAMA_INGAME_ROSTER,
        "Vet'ion", VETION_INGAME_ROSTER,
        "Venenatis", VENENATIS_INGAME_ROSTER,
        "Abyssal Sire", 8,
        "Alchemical Hydra", 12,
        "Amoxliatl", 9,
        "Araxxor", 12,
        "Artio", 2);

    /** Tasks for one Chronicle boss, easiest tier first. Empty for bosses with no listed task and for raids. */
    public static List<Task> forBoss(String boss) {
        if (boss == null) return List.of();
        List<Task> own = BY_BOSS.getOrDefault(boss, List.of());
        if (!MOONS.contains(boss) || boss.equals(SHARED_MOON)) return List.copyOf(own);
        List<Task> all = new ArrayList<>(BY_BOSS.getOrDefault(SHARED_MOON, List.of()));
        all.addAll(own);
        all.sort(Comparator.comparingInt(t -> TIERS.indexOf(t.tier())));
        return List.copyOf(all);
    }

    /** Known in-game rosters use that count. Other bosses report the listed set as their own scope. */
    public static Coverage coverage(String boss) {
        int listed = forBoss(boss).size();
        String canonical = canonicalRosterBoss(boss);
        Integer inGame = canonical == null ? null : IN_GAME_ROSTER.get(canonical);
        if (inGame != null) return new Coverage(canonical, listed, inGame, rosterLabel(canonical, listed, inGame));
        return new Coverage(boss == null ? "" : boss, listed, Math.max(1, listed),
            "Listed tasks · " + listed);
    }

    public static boolean knownInGameRoster(String boss) {
        return canonicalRosterBoss(boss) != null;
    }

    /** True when this boss's Chronicle list includes its kill-count tasks. */
    public static boolean listsKillCountTasks(String boss) {
        return knownInGameRoster(boss);
    }

    private static String canonicalRosterBoss(String boss) {
        if (boss == null) return null;
        if (IN_GAME_ROSTER.containsKey(boss)) return boss;
        for (String known : IN_GAME_ROSTER.keySet()) if (known.equalsIgnoreCase(boss)) return known;
        return null;
    }

    public static String zulrahCoverageLabel(int listed) {
        return rosterLabel("Zulrah", listed, ZULRAH_INGAME_ROSTER);
    }

    public static String rosterLabel(String boss, int listed, int inGame) {
        String name = boss == null ? "" : boss;
        if (listed == inGame)
            return "Full " + name + " roster · " + listed + " of " + inGame + " in-game tasks";
        return "Partial " + name + " list · " + listed + " of " + inGame
            + " in-game tasks · this count is not the full roster";
    }

    public static Set<String> bosses() { return new TreeSet<>(BY_BOSS.keySet()); }
    public static int taskCount() { return BY_BOSS.values().stream().mapToInt(List::size).sum(); }
}
