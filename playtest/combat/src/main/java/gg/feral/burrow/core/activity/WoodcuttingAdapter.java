package gg.feral.burrow.core.activity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CA-BUILD-01: woodcutting, the first Current Activity prototype. Data only; the behaviour is
 * {@link GatheringAdapter}.
 *
 * <p>Sources (RuneLite tag runelite-parent-1.13.5, commit 338e90a, read 2026-11-15):
 * <ul>
 *   <li>Chat line: {@code WoodcuttingPlugin.WOOD_CUT_PATTERN}, delivered as SPAM, GAMEMESSAGE or MESBOX.</li>
 *   <li>Item ids: {@code net.runelite.api.gameval.ItemID} constants named in {@link #LOGS}.</li>
 * </ul>
 * Not verified in a live client. Tree type is inferred from the log item that appeared; logs that never reach
 * the inventory (log basket, infernal axe, full inventory) are reported as hidden gains, not guessed.
 */
public final class WoodcuttingAdapter {
    private WoodcuttingAdapter() {}

    public static final String ID = "woodcutting";
    public static final String SKILL = "Woodcutting";
    /** Same text as RuneLite's WOOD_CUT_PATTERN. */
    public static final Pattern GAIN_CHAT = Pattern.compile("You get (?:some|an)[\\w ]+(?:logs?|mushrooms)\\.");

    public static final int LOGS_ID = 1511;          // ItemID.LOGS
    public static final int OAK_LOGS = 1521;         // ItemID.OAK_LOGS
    public static final int WILLOW_LOGS = 1519;      // ItemID.WILLOW_LOGS
    public static final int MAPLE_LOGS = 1517;       // ItemID.MAPLE_LOGS
    public static final int YEW_LOGS = 1515;         // ItemID.YEW_LOGS
    public static final int MAGIC_LOGS = 1513;       // ItemID.MAGIC_LOGS
    public static final int ACHEY_TREE_LOGS = 2862;  // ItemID.ACHEY_TREE_LOGS
    public static final int MAHOGANY_LOGS = 6332;    // ItemID.MAHOGANY_LOGS
    public static final int TEAK_LOGS = 6333;        // ItemID.TEAK_LOGS
    public static final int ARCTIC_PINE_LOGS = 10810;// ItemID.ARCTIC_PINE_LOG
    public static final int JUNIPER_LOGS = 13355;    // ItemID.JUNIPER_LOGS
    public static final int REDWOOD_LOGS = 19669;    // ItemID.REDWOOD_LOGS
    public static final int BLISTERWOOD_LOGS = 24691;// ItemID.BLISTERWOOD_LOGS

    /** Unnoted log items only. Noted and placeholder variants are never produced by cutting. */
    public static final Map<Integer, String> LOGS;
    static {
        Map<Integer, String> logs = new LinkedHashMap<>();
        logs.put(LOGS_ID, "Logs");
        logs.put(OAK_LOGS, "Oak logs");
        logs.put(WILLOW_LOGS, "Willow logs");
        logs.put(TEAK_LOGS, "Teak logs");
        logs.put(MAPLE_LOGS, "Maple logs");
        logs.put(MAHOGANY_LOGS, "Mahogany logs");
        logs.put(ACHEY_TREE_LOGS, "Achey tree logs");
        logs.put(ARCTIC_PINE_LOGS, "Arctic pine logs");
        logs.put(YEW_LOGS, "Yew logs");
        logs.put(JUNIPER_LOGS, "Juniper logs");
        logs.put(BLISTERWOOD_LOGS, "Blisterwood logs");
        logs.put(MAGIC_LOGS, "Magic logs");
        logs.put(REDWOOD_LOGS, "Redwood logs");
        LOGS = java.util.Collections.unmodifiableMap(logs);
    }

    /** Without animation ids: detection and counting work; a slow tree may read as idle between logs. */
    public static GatheringAdapter create() { return create(Set.of()); }

    /**
     * @param choppingAnimations RuneLite's woodcutting animation ids, supplied by the host from
     *                           {@code AnimationID}. They only keep an active session awake; they never count.
     */
    public static GatheringAdapter create(Set<Integer> choppingAnimations) {
        return new GatheringAdapter(ID, "Woodcutting", LOGS_ID, SKILL, "Logs", GAIN_CHAT, LOGS, choppingAnimations,
            EnginePolicy.defaults().pairingWindowTicks());
    }
}
