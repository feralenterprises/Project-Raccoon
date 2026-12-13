package gg.feral.burrow.deathkeep;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * TPT-WILD-NATIVE-S1: the research §4.2 capture state machine. Pure: it never touches RuneLite. The adapter feeds
 * it observations and, when {@link #tick} answers {@link Decision#READ}, performs one read pass and calls
 * {@link #complete}.
 *
 * <p>Rules: a capture is read only after an init (972) or redraw (974) cycle and one further game tick with no
 * DEATHKEEP container or VALUE change. An owner toggle click makes the window STALE until a fresh 972; no 972
 * within {@link #NO_RESPONSE_TICKS} is NO_RESPONSE. A carried change while open is INVALIDATED until a fresh 972.
 * Closing before a read is INCOMPLETE. A changed account discards everything. Nothing here clicks, runs scripts or
 * writes containers.
 */
public final class DeathKeepCaptureMachine {
    /** The 40-client-cycle button reset (script 3455) is under one game tick; allow three ticks for the server. */
    public static final int NO_RESPONSE_TICKS = 3;
    /** Neither 972 nor 974 observed this many ticks after the window loaded: the cache scripts differ. */
    public static final int SCRIPT_WAIT_TICKS = 5;

    public enum Decision { NONE, READ }

    private enum Phase { IDLE, PENDING, DONE, STALE, INVALIDATED }

    /** Everything one client-thread read pass produced. Null arrays/lists mean that read was unavailable. */
    public static final class WindowRead {
        private final String accountKey;
        private final int[][] items;
        private final int[][] markers;
        private final List<DeathKeepCapture.Drawn> drawn;
        private final Map<String, String> sectionHeaders;
        private final String valueText;
        private final List<DeathKeepCapture.Slot> inventory;
        private final List<DeathKeepCapture.Slot> equipment;
        private final int bondsInInventory;
        private final Integer ironman;
        private final Integer hcMain;
        private final List<String> worldTypes;
        private final Integer clientRevision;
        private final String pluginVersion;
        private final long nowMillis;
        public WindowRead(String accountKey, int[][] items, int[][] markers, List<DeathKeepCapture.Drawn> drawn, Map<String, String> sectionHeaders, String valueText, List<DeathKeepCapture.Slot> inventory, List<DeathKeepCapture.Slot> equipment, int bondsInInventory, Integer ironman, Integer hcMain, List<String> worldTypes, Integer clientRevision, String pluginVersion, long nowMillis) {
            this.accountKey = accountKey;
            this.items = items;
            this.markers = markers;
            this.drawn = drawn;
            this.sectionHeaders = sectionHeaders;
            this.valueText = valueText;
            this.inventory = inventory;
            this.equipment = equipment;
            this.bondsInInventory = bondsInInventory;
            this.ironman = ironman;
            this.hcMain = hcMain;
            this.worldTypes = worldTypes;
            this.clientRevision = clientRevision;
            this.pluginVersion = pluginVersion;
            this.nowMillis = nowMillis;
        }
        public String accountKey() { return accountKey; }
        public int[][] items() { return items; }
        public int[][] markers() { return markers; }
        public List<DeathKeepCapture.Drawn> drawn() { return drawn; }
        public Map<String, String> sectionHeaders() { return sectionHeaders; }
        public String valueText() { return valueText; }
        public List<DeathKeepCapture.Slot> inventory() { return inventory; }
        public List<DeathKeepCapture.Slot> equipment() { return equipment; }
        public int bondsInInventory() { return bondsInInventory; }
        public Integer ironman() { return ironman; }
        public Integer hcMain() { return hcMain; }
        public List<String> worldTypes() { return worldTypes; }
        public Integer clientRevision() { return clientRevision; }
        public String pluginVersion() { return pluginVersion; }
        public long nowMillis() { return nowMillis; }
    }

    private Phase phase = Phase.IDLE;
    private long generation;
    private String accountKey;
    private int openTick, lastChangeTick, toggleClickTick = -1;
    private Object[] initArgs;
    private boolean initSeen, redrawSeen;
    private String lastValue;
    private final TreeSet<Integer> scriptsSeen = new TreeSet<>();
    private DeathKeepCapture.State lastState = null;
    private final List<String> lastReasons = new ArrayList<>();

    /** True while the window is believed open; the adapter only reads the client then. */
    public boolean armed() { return phase != Phase.IDLE; }
    public long generation() { return generation; }
    /** Latest outcome for diagnostics: null until something happened. */
    public DeathKeepCapture.State lastState() { return lastState; }
    public List<String> lastReasons() { return List.copyOf(lastReasons); }

    /** WidgetLoaded(4). {@code accountKey} null (not logged in / no hash) never arms. */
    public void windowLoaded(String accountKey, int tick) {
        if (accountKey == null) { reset("ACCOUNT_UNAVAILABLE"); return; }
        beginGeneration(accountKey, tick);
        initArgs = null; initSeen = false; redrawSeen = false; scriptsSeen.clear();
        lastValue = null;
    }

    /** ScriptPreFired(972). {@code args} may be null when RuneLite gives no root ScriptEvent. */
    public void initFired(String accountKey, Object[] args, int tick) {
        if (accountKey == null) return;
        if (phase == Phase.IDLE || !accountKey.equals(this.accountKey)) windowLoaded(accountKey, tick);
        else beginGeneration(accountKey, tick); // a server re-send after a toggle or carried change
        initArgs = args == null ? null : args.clone();
        initSeen = true;
        redrawSeen = false;
        toggleClickTick = -1;
        scriptsSeen.add(DeathKeepDecoder.SCRIPT_INIT);
    }

    /** ScriptPostFired(974), or ScriptPostFired(972), which calls 974 inline. */
    public void redrawFinished(int scriptId, int tick) {
        if (phase == Phase.IDLE) return;
        scriptsSeen.add(scriptId);
        redrawSeen = true;
        lastChangeTick = tick;
        if (phase == Phase.DONE) beginGeneration(accountKey, tick); // contents redrawn after a completed read
    }

    /** ItemContainerChanged for 584 or 468. */
    public void deathKeepContainerChanged(int tick) {
        if (phase == Phase.IDLE) return;
        lastChangeTick = tick;
        if (phase == Phase.DONE) { beginGeneration(accountKey, tick); redrawSeen = false; }
    }

    /** ItemContainerChanged for INVENTORY or EQUIPMENT while open: the shown result no longer matches what is carried. */
    public void carriedChanged(int tick) {
        if (phase == Phase.IDLE) return;
        phase = Phase.INVALIDATED;
        lastChangeTick = tick;
        record(DeathKeepCapture.State.INVALIDATED, "CARRIED_CHANGED_WHILE_OPEN");
    }

    /** The owner clicked one of BUTTON0..3 (observed through MenuOptionClicked; TPT never clicks). */
    public void toggleClicked(int tick) {
        if (phase == Phase.IDLE) return;
        phase = Phase.STALE;
        toggleClickTick = tick;
        record(DeathKeepCapture.State.STALE, "TOGGLE_IN_FLIGHT");
    }

    /** Logout, hop, login, plugin stop or account change. */
    public void reset(String reason) {
        if (phase == Phase.PENDING) record(DeathKeepCapture.State.INCOMPLETE, reason);
        phase = Phase.IDLE;
        accountKey = null; initArgs = null; initSeen = false; redrawSeen = false; toggleClickTick = -1;
        scriptsSeen.clear();
    }

    /** Called every game tick while {@link #armed()}. */
    public Decision tick(int tick, boolean windowOpen, String valueText) {
        if (phase == Phase.IDLE) return Decision.NONE;
        if (!windowOpen) {
            if (phase == Phase.PENDING) record(DeathKeepCapture.State.INCOMPLETE, "WINDOW_CLOSED_BEFORE_READ");
            phase = Phase.IDLE;
            accountKey = null;
            return Decision.NONE;
        }
        if (!Objects.equals(valueText, lastValue)) { lastValue = valueText; lastChangeTick = tick; }
        if (phase == Phase.STALE) {
            if (toggleClickTick >= 0 && tick - toggleClickTick > NO_RESPONSE_TICKS) {
                record(DeathKeepCapture.State.NO_RESPONSE, "NO_SERVER_RESEND_AFTER_TOGGLE");
                toggleClickTick = -1;
            }
            return Decision.NONE;
        }
        if (phase != Phase.PENDING) return Decision.NONE;
        if (!initSeen && !redrawSeen) {
            if (tick - openTick > SCRIPT_WAIT_TICKS) return Decision.READ; // completes as UNKNOWN / SCRIPT_MISMATCH
            return Decision.NONE;
        }
        return tick - lastChangeTick >= 1 ? Decision.READ : Decision.NONE;
    }

    /**
     * Turn one read pass into a capture and leave the PENDING phase. Returns null (nothing to store) when the
     * account changed or the machine was not pending.
     */
    public DeathKeepCapture complete(WindowRead r, int tick) {
        if (phase != Phase.PENDING || r == null) return null;
        if (r.accountKey() == null || !r.accountKey().equals(accountKey)) {
            reset("ACCOUNT_CHANGED");
            record(DeathKeepCapture.State.INVALIDATED, "ACCOUNT_CHANGED");
            return null;
        }
        List<String> reasons = new ArrayList<>();
        DeathKeepCapture.State state = DeathKeepCapture.State.COMPLETE;
        if (!initSeen && !redrawSeen) { reasons.add("SCRIPT_MISMATCH no 972/974 observed"); state = DeathKeepCapture.State.UNKNOWN; }
        DeathKeepCapture.Toggles toggles = DeathKeepDecoder.toggles(initArgs);
        if (toggles.source() == DeathKeepCapture.ToggleSource.UNAVAILABLE)
            reasons.add(initSeen ? "SCRIPT_972_ARGS_UNREADABLE" : "SCRIPT_972_NOT_OBSERVED");
        if (r.items() == null) { reasons.add("DEATHKEEP_ITEMS_ABSENT"); state = DeathKeepCapture.State.UNKNOWN; }
        if (r.markers() == null) { reasons.add("DIANGO_HOLS_SACK_ABSENT"); state = DeathKeepCapture.State.UNKNOWN; }
        if (r.ironman() == null) reasons.add("IRONMAN_VARBIT_UNREADABLE fee cap unknown");
        List<DeathKeepCapture.Entry> entries = DeathKeepDecoder.entries(r.items(), r.markers(), r.ironman());
        List<DeathKeepCapture.Drawn> drawn = r.drawn() == null ? List.of() : r.drawn();
        if (r.drawn() == null) reasons.add("SECTION_CHILDREN_UNREADABLE");
        if (r.inventory() == null || r.equipment() == null) reasons.add("CARRIED_SNAPSHOT_UNREADABLE");
        String mismatch = DeathKeepDecoder.countMismatch(toggles, entries, drawn, r.bondsInInventory());
        if (mismatch != null && !reasons.contains(mismatch)) reasons.add(mismatch);
        Map<String, String> headers = r.sectionHeaders() == null ? Map.of() : r.sectionHeaders();
        DeathKeepCapture.FeeHeader fee = DeathKeepDecoder.feeHeader(headers.get("GRAVE"));
        Long markerFee = r.markers() == null ? null : DeathKeepDecoder.totalFee(entries, r.ironman());
        if (fee.mode() == DeathKeepCapture.FeeHeader.Mode.FEE && markerFee != null && !markerFee.equals(fee.fee()))
            reasons.add("FEE_MISMATCH header=" + fee.fee() + " markers=" + markerFee);
        if (fee.mode() == DeathKeepCapture.FeeHeader.Mode.UNRECOGNISED) reasons.add("FEE_HEADER_UNRECOGNISED");
        Long risk = DeathKeepDecoder.guideRisk(r.valueText());
        if (r.valueText() != null && risk == null) reasons.add("VALUE_TEXT_NOT_SINGLE_NUMBER");
        if (state == DeathKeepCapture.State.COMPLETE && !reasons.stream().allMatch(DeathKeepCaptureMachine::informational))
            state = DeathKeepCapture.State.PARTIAL;
        DeathKeepCapture.Context ctx = new DeathKeepCapture.Context(accountKey, r.ironman(), r.hcMain(), r.worldTypes(),
            r.clientRevision(), r.pluginVersion(), new ArrayList<>(scriptsSeen), r.nowMillis(), tick);
        DeathKeepCapture capture = new DeathKeepCapture(DeathKeepCapture.SCHEMA_VERSION, state, reasons, generation, ctx,
            toggles, r.items() != null, r.markers() != null, entries, drawn, headers, fee, markerFee, r.valueText(), risk,
            r.inventory(), r.equipment(), r.bondsInInventory());
        phase = Phase.DONE;
        lastState = state;
        lastReasons.clear();
        lastReasons.addAll(reasons);
        return capture;
    }

    /** Reasons that leave a capture COMPLETE: they only say a derived convenience field is unknown. */
    private static boolean informational(String reason) {
        return reason.startsWith("IRONMAN_VARBIT_UNREADABLE") || reason.equals("VALUE_TEXT_NOT_SINGLE_NUMBER");
    }

    private void beginGeneration(String key, int tick) {
        accountKey = key;
        phase = Phase.PENDING;
        generation++;
        openTick = tick;
        lastChangeTick = tick;
        record(DeathKeepCapture.State.PENDING, null);
    }

    private void record(DeathKeepCapture.State s, String reason) {
        lastState = s;
        lastReasons.clear();
        if (reason != null) lastReasons.add(reason);
    }
}
