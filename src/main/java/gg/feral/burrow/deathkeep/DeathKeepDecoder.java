package gg.feral.burrow.deathkeep;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TPT-WILD-NATIVE-S1: pure decoding of values the native Items Kept on Death window exposes.
 *
 * <p>Every rule here mirrors a line of the pinned decompilation (runelite/cs2-scripts @ d022d6f7). Nothing here
 * ranks items, prices items or predicts an outcome. Unreadable input decodes to null (UNKNOWN), never to zero.
 */
public final class DeathKeepDecoder {
    private DeathKeepDecoder() {}

    /** Interface group DEATHKEEP and its components (RuneLite gameval.InterfaceID @ 8f2aca16). */
    public static final int GROUP = 4;
    public static final int UNIVERSE = 0x0004_0000, ITEMS = 0x0004_0005, KEPT = 0x0004_0006, GRAVE = 0x0004_0007,
        PKER = 0x0004_0008, COINS = 0x0004_0009, DELETED = 0x0004_000a, RIGHT = 0x0004_000c,
        BUTTON0 = 0x0004_000e, BUTTON1 = 0x0004_000f, BUTTON2 = 0x0004_0010, BUTTON3 = 0x0004_0011, VALUE = 0x0004_0012;
    /** Inventories (gameval.InventoryID @ 8f2aca16). */
    public static final int INV_DEATHKEEP_ITEMS = 584, INV_DIANGO_HOLS_SACK = 468;
    /** Scripts: 972 deathkeep_init (server-invoked), 974 deathkeep_left_redraw (proc). */
    public static final int SCRIPT_INIT = 972, SCRIPT_REDRAW = 974;
    /** Proc 974 reads only slots 0..49 of DEATHKEEP_ITEMS. */
    public static final int DRAWN_SLOT_LIMIT = 50;
    /** Varbits %ironman and %hc_main (gameval.VarbitID @ 8f2aca16). */
    public static final int VARBIT_IRONMAN = 1777, VARBIT_HC_MAIN = 16684;

    /** What a drawn item's Check text says, from the exact strings in procs 976-980, 1695, 4905, 4906. */
    public enum CheckKind {
        PROTECTED, PROTECTED_DOWNGRADED, ALWAYS_KEPT, KEPT_DOWNGRADED, KEPT_DISASSEMBLED, KEPT_ORNAMENT_LOST,
        GRAVE, GRAVE_DOWNGRADED, GROUND_DROP, GROUND_DROP_DOWNGRADED, COINS, LOST_TO_KILLER, DELETED,
        QUIVER_TO_GRAVE, QUIVER_TO_KILLER, UNRECOGNISED, UNAVAILABLE
    }

    /**
     * Decode the arguments of script 972 from {@code ScriptEvent.getArguments()}. RuneLite places the script ID at
     * index 0 (as the existing Collection Log capture reads it), so 11 elements are expected; 10 are accepted
     * without the ID. Any other shape, or a wrong type, yields {@link DeathKeepCapture.Toggles#unavailable()}.
     */
    public static DeathKeepCapture.Toggles toggles(Object[] args) {
        if (args == null) return DeathKeepCapture.Toggles.unavailable();
        int o;
        if (args.length == 11 && args[0] instanceof Integer && (Integer) args[0] == SCRIPT_INIT) o = 1;
        else if (args.length == 10) o = 0;
        else return DeathKeepCapture.Toggles.unavailable();
        Integer skull = asInt(args[o]), protect = asInt(args[o + 1]), level = asInt(args[o + 2]), pvp = asInt(args[o + 3]);
        Integer count = asInt(args[o + 5]);
        if (skull == null || protect == null || level == null || pvp == null || count == null || !(args[o + 4] instanceof String))
            return DeathKeepCapture.Toggles.unavailable();
        String banner = (String) args[o + 4];
        List<Integer> ids = new ArrayList<>();
        for (int i = o + 6; i < o + 10; i++) {
            Integer id = asInt(args[i]);
            if (id == null) return DeathKeepCapture.Toggles.unavailable();
            if (id > 0) ids.add(id); // cs2 null obj arrives as -1
        }
        // proc 974 draws obj5..obj8 only when int4 > 0
        if (count <= 0) ids = List.of();
        return new DeathKeepCapture.Toggles(DeathKeepCapture.ToggleSource.SCRIPT_972_ARGS, skull, protect == 1, level,
            pvp == 1, banner, count, ids);
    }

    private static Integer asInt(Object o) { return o instanceof Integer ? (Integer) o : null; }

    /**
     * Pair 584 and 468 slot by slot. {@code items}/{@code markers} hold {id, quantity} pairs per slot (id &lt;= 0 = empty).
     * A null {@code markers} array (container absent) leaves every marker null and the category DELETED as proc 974
     * would draw it; the capture is then marked PARTIAL by the caller, never trusted as a result.
     * {@code ironman} null makes every entry fee null because the fee cap depends on it.
     */
    public static List<DeathKeepCapture.Entry> entries(int[][] items, int[][] markers, Integer ironman) {
        List<DeathKeepCapture.Entry> out = new ArrayList<>();
        if (items == null) return out;
        Long cap = feeCap(ironman);
        for (int slot = 0; slot < items.length; slot++) {
            int[] it = items[slot];
            if (it == null || it[0] <= 0) continue;
            Integer markerId = null, markerQty = null;
            if (markers != null && slot < markers.length && markers[slot] != null && markers[slot][0] > 0) {
                markerId = markers[slot][0];
                markerQty = markers[slot][1];
            }
            DeathKeepCategory cat = DeathKeepCategory.fromMarker(markerId == null ? -1 : markerId);
            Long perUnit = cat.carriesValue() && markerQty != null ? (long) markerQty - 1L : null;
            Long fee = null;
            if ((cat == DeathKeepCategory.GRAVE || cat == DeathKeepCategory.GRAVE_DOWNGRADED) && perUnit != null && cap != null)
                fee = entryFee(it[1], perUnit, cap);
            out.add(new DeathKeepCapture.Entry(slot, it[0], it[1], markerId, markerQty, cat, perUnit, fee));
        }
        return out;
    }

    /** Proc 974: cap 500,000, halved when %ironman != 0. Unknown account type gives an unknown cap. */
    public static Long feeCap(Integer ironman) {
        if (ironman == null) return null;
        return ironman != 0 ? 250_000L : 500_000L;
    }

    /** Proc 979 return value: quantity x per-unit fee, or the cap when that would overflow a signed 32-bit int. */
    public static long entryFee(int quantity, long perUnitFee, long cap) {
        if (quantity <= 0) return 0L;
        if (Integer.MAX_VALUE / quantity < perUnitFee) return cap;
        return quantity * perUnitFee;
    }

    /** Proc 974 header total: running min(cap, total + min(cap, entryFee)). Null when the cap or any grave fee is unknown. */
    public static Long totalFee(List<DeathKeepCapture.Entry> entries, Integer ironman) {
        Long cap = feeCap(ironman);
        if (cap == null) return null;
        long total = 0;
        for (DeathKeepCapture.Entry e : entries) {
            if (e.category() != DeathKeepCategory.GRAVE && e.category() != DeathKeepCategory.GRAVE_DOWNGRADED) continue;
            if (e.entryFee() == null) return null;
            total = Math.min(cap, total + Math.min(cap, e.entryFee()));
        }
        return total;
    }

    private static final Pattern FEE = Pattern.compile("Fee:\\s*([0-9][0-9,]*)\\s*coins?");

    /** Parse the GRAVE header text set by proc 974. */
    public static DeathKeepCapture.FeeHeader feeHeader(String raw) {
        if (raw == null || raw.isBlank()) return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.ABSENT, null);
        String t = plain(raw);
        if (t.startsWith("Items DROPPED")) return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.DROPPED, null);
        if (t.startsWith("Items that are LOST")) return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.LOST, null);
        if (t.contains("Fee: None")) return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.FEE, 0L);
        Matcher m = FEE.matcher(t);
        if (m.find()) {
            Long v = parseLong(m.group(1));
            if (v != null) return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.FEE, v);
        }
        return new DeathKeepCapture.FeeHeader(DeathKeepCapture.FeeHeader.Mode.UNRECOGNISED, null);
    }

    private static final Pattern NUMBER = Pattern.compile("[0-9][0-9,]*");

    /**
     * Parse the VALUE (guide risk) text. No inspected script writes it, so its exact format is unconfirmed: a value is
     * returned only when the plain text holds exactly one number. Anything else is null and the raw text is kept.
     */
    public static Long guideRisk(String raw) {
        if (raw == null) return null;
        Matcher m = NUMBER.matcher(plain(raw));
        String only = null;
        while (m.find()) {
            if (only != null) return null;
            only = m.group();
        }
        return only == null ? null : parseLong(only);
    }

    private static Long parseLong(String digits) {
        try { return Long.parseLong(digits.replace(",", "")); } catch (NumberFormatException e) { return null; }
    }

    /** Remove cs2 colour/format tags; a line break becomes a space. */
    public static String plain(String raw) {
        if (raw == null) return null;
        return raw.replaceAll("(?i)<br>", " ").replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
    }

    /**
     * The explanation string a drawn item's Check option prints. Procs set {@code cc_setonop("deathkeep_opitem(event_com,
     * event_comsubid, $string0)")}; {@code Widget.getOnOpListener()} returns those arguments. The last String is the text.
     */
    public static String checkText(Object[] onOp) {
        if (onOp == null) return null;
        for (int i = onOp.length - 1; i >= 0; i--) if (onOp[i] instanceof String) return (String) onOp[i];
        return null;
    }

    /** Classify a Check text by the exact phrases in the procs. Order matters: more specific phrases first. */
    public static CheckKind checkKind(String raw) {
        if (raw == null) return CheckKind.UNAVAILABLE;
        String t = plain(raw);
        if (t.contains("You'll protect a downgraded version")) return CheckKind.PROTECTED_DOWNGRADED;
        if (t.contains("You'll protect your")) return CheckKind.PROTECTED;
        if (t.contains("You'll keep the disassembled version")) return CheckKind.KEPT_DISASSEMBLED;
        if (t.contains("ornament kit will be lost")) return CheckKind.KEPT_ORNAMENT_LOST;
        if (t.contains("You'll keep a downgraded version")) return CheckKind.KEPT_DOWNGRADED;
        if (t.contains("You'll always keep")) return CheckKind.ALWAYS_KEPT;
        if (t.contains("will be emptied from") && t.contains("to the player that killed you")) return CheckKind.QUIVER_TO_KILLER;
        if (t.contains("will be emptied from")) return CheckKind.QUIVER_TO_GRAVE;
        if (t.contains("as coins")) return CheckKind.COINS;
        if (t.contains("A downgraded version") && t.contains("drop on the ground")) return CheckKind.GROUND_DROP_DOWNGRADED;
        if (t.contains("A downgraded version") && t.contains("gravestone")) return CheckKind.GRAVE_DOWNGRADED;
        if (t.contains("drop on the ground")) return CheckKind.GROUND_DROP;
        if (t.contains("sent to your gravestone")) return CheckKind.GRAVE;
        if (t.contains("lost to the player who kills you")) return CheckKind.LOST_TO_KILLER;
        if (t.contains("will be deleted")) return CheckKind.DELETED;
        return CheckKind.UNRECOGNISED;
    }

    /**
     * Research §4.2 consistency check. Proc 974 draws: protected objects (when int4 &gt; 0), one child per non-empty
     * 584 slot below 50, one per inventory bond, and Dizana's quiver ammo. Quiver children are recognised by their
     * Check text. Returns null when the counts agree, otherwise a reason string.
     */
    public static String countMismatch(DeathKeepCapture.Toggles toggles, List<DeathKeepCapture.Entry> entries,
                                       List<DeathKeepCapture.Drawn> drawn, int bonds) {
        if (toggles.source() != DeathKeepCapture.ToggleSource.SCRIPT_972_ARGS) return "TOGGLES_UNAVAILABLE";
        long fromContainer = entries.stream().filter(e -> e.slot() < DRAWN_SLOT_LIMIT).count();
        if (entries.stream().anyMatch(e -> e.slot() >= DRAWN_SLOT_LIMIT)) return "ITEMS_BEYOND_DRAWN_SLOT_LIMIT";
        long quiver = drawn.stream().filter(d -> d.checkKind() == CheckKind.QUIVER_TO_GRAVE || d.checkKind() == CheckKind.QUIVER_TO_KILLER).count();
        long expected = fromContainer + toggles.protectedIds().size() + bonds;
        long actual = drawn.size() - quiver;
        return expected == actual ? null : "DRAWN_COUNT_MISMATCH expected=" + expected + " drawn=" + actual;
    }
}
