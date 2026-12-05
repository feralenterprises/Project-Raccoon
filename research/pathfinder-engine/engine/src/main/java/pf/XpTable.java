package pf;

/**
 * PF-E03. Standard skill experience table for base levels 1-99 in whole client XP, computed from the published level
 * formula (project-authored implementation; checked in tests against reference values, see RuneLite
 * {@code Experience} @ 8397ec7 cited in PF-K06). Virtual levels above 99 are deliberately not supported as targets.
 */
final class XpTable {
    static final int MAX_LEVEL = 99;
    static final long CAP_XP = 200_000_000L;
    private static final long[] THRESHOLD = new long[MAX_LEVEL + 1];

    static {
        double points = 0;
        THRESHOLD[1] = 0;
        for (int level = 1; level < MAX_LEVEL; level++) {
            points += Math.floor(level + 300.0 * Math.pow(2.0, level / 7.0));
            THRESHOLD[level + 1] = (long) Math.floor(points / 4.0);
        }
    }

    private XpTable() {}

    /** Whole XP needed for base level {@code level} (1-99). */
    static long threshold(int level) {
        if (level < 1 || level > MAX_LEVEL) throw new IllegalArgumentException("level outside 1-99: " + level);
        return THRESHOLD[level];
    }

    /** Base level for a whole-XP total (0 to the cap). */
    static int levelFor(long xp) {
        if (xp < 0 || xp > CAP_XP) throw new IllegalArgumentException("xp outside 0-" + CAP_XP + ": " + xp);
        int level = 1;
        while (level < MAX_LEVEL && THRESHOLD[level + 1] <= xp) level++;
        return level;
    }
}
