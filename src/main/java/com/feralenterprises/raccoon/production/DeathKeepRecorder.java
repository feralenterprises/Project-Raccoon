package com.feralenterprises.raccoon.production;

import gg.feral.burrow.deathkeep.DeathKeepCapture;
import gg.feral.burrow.deathkeep.DeathKeepCaptureMachine;
import gg.feral.burrow.deathkeep.DeathKeepCategory;
import gg.feral.burrow.deathkeep.DeathKeepDecoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.widgets.Widget;

/**
 * TPT-WILD-NATIVE-S1: read-only recorder for the native Items Kept on Death window (interface 4).
 *
 * <p>The owner opens and operates the window. This class only reads: widget getters, item containers, varbits and
 * world flags. It never calls runScript, never creates or consumes menu entries, never clicks a toggle or Check, and
 * never writes a container. Every method runs on the RuneLite client thread (event-bus callbacks). Until the window
 * has loaded it touches nothing on the client at all, so hosts without the interface are unaffected.
 *
 * <p>COMPLETE captures (and PARTIAL / UNKNOWN diagnostics) are written as JSON under a private folder in the owner's
 * RuneLite plugin data folder, on a background thread. Ported from Project Burrow (TPT-WILD-NATIVE-S1).
 */
final class DeathKeepRecorder {
    public static final String RECORDER_VERSION = "TPT-WILD-NATIVE-S1";
    private static final int INVENTORY = 93, EQUIPMENT = 94;
    private static final int[] SECTIONS = {
        DeathKeepDecoder.KEPT, DeathKeepDecoder.GRAVE, DeathKeepDecoder.PKER, DeathKeepDecoder.COINS, DeathKeepDecoder.DELETED};
    private static final String[] SECTION_NAMES = {"KEPT", "GRAVE", "PKER", "COINS", "DELETED"};

    private final Client client;
    private final DeathKeepFiles store;
    private final DeathKeepCaptureMachine machine = new DeathKeepCaptureMachine();
    private final ExecutorService writer;
    private String lastFingerprint;
    private volatile boolean lastWritten;
    private volatile String lastError;
    private volatile Runnable onCompleteWritten;

    DeathKeepRecorder(Client client, DeathKeepFiles store) {
        this.client = client;
        this.store = store;
        this.writer = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "tpt-deathkeep-writer");
            t.setDaemon(true);
            return t;
        });
    }

    public DeathKeepCaptureMachine machine() { return machine; }
    DeathKeepFiles store() { return store; }
    /** TPT-WILD-NATIVE-S3: run (on the writer thread) after a COMPLETE capture is saved. */
    public void setOnCompleteWritten(Runnable r) { onCompleteWritten = r; }
    public boolean lastWritten() { return lastWritten; }
    public String lastError() { return lastError; }

    public void onWidgetLoaded(int groupId, long accountHash) {
        if (groupId != DeathKeepDecoder.GROUP) return;
        machine.windowLoaded(DeathKeepFiles.accountKey(accountHash), tick());
        lastFingerprint = null;
    }

    public void onScriptPreFired(int scriptId, Object[] args, long accountHash) {
        if (scriptId != DeathKeepDecoder.SCRIPT_INIT) return;
        machine.initFired(DeathKeepFiles.accountKey(accountHash), args, tick());
    }

    public void onScriptPostFired(int scriptId) {
        if (scriptId != DeathKeepDecoder.SCRIPT_INIT && scriptId != DeathKeepDecoder.SCRIPT_REDRAW) return;
        if (!machine.armed()) return;
        machine.redrawFinished(scriptId, tick());
    }

    public void onItemContainerChanged(int containerId) {
        if (!machine.armed()) return;
        if (containerId == DeathKeepDecoder.INV_DEATHKEEP_ITEMS || containerId == DeathKeepDecoder.INV_DIANGO_HOLS_SACK)
            machine.deathKeepContainerChanged(tick());
        else if (containerId == INVENTORY || containerId == EQUIPMENT)
            machine.carriedChanged(tick());
    }

    /** {@code param1} of an owner's MenuOptionClicked. Only observed; the click itself is the owner's. */
    public void onMenuOptionClicked(int param1) {
        if (!machine.armed()) return;
        if (param1 >= DeathKeepDecoder.BUTTON0 && param1 <= DeathKeepDecoder.BUTTON3) machine.toggleClicked(tick());
    }

    /** Logout, login and world hop clear everything. LOADING (map chunk) keeps the open window. */
    public void onGameStateChanged(GameState state) {
        if (state == GameState.LOGGED_IN || state == GameState.LOADING) return;
        machine.reset("GAME_STATE_" + state);
        lastFingerprint = null;
    }

    public void onGameTick(long accountHash) {
        if (!machine.armed()) return;
        String key = DeathKeepFiles.accountKey(accountHash);
        Widget universe = client.getWidget(DeathKeepDecoder.UNIVERSE);
        boolean open = universe != null && !universe.isHidden();
        String value = open ? text(client.getWidget(DeathKeepDecoder.VALUE)) : null;
        int now = tick();
        if (machine.tick(now, open, value) != DeathKeepCaptureMachine.Decision.READ) return;
        DeathKeepCapture capture = machine.complete(read(key), now);
        if (capture == null || !DeathKeepFiles.stored(capture.state())) return;
        String fp = capture.fingerprint();
        if (fp.equals(lastFingerprint)) return; // same answer re-sent: nothing new to record
        lastFingerprint = fp;
        writer.execute(() -> {
            try {
                lastWritten = store.write(capture); lastError = null;
                Runnable after = onCompleteWritten;
                if (after != null && lastWritten && capture.state() == DeathKeepCapture.State.COMPLETE) after.run();
            }
            catch (Exception e) { lastError = e.getClass().getSimpleName() + ": " + e.getMessage(); }
        });
    }

    public void shutDown() {
        machine.reset("PLUGIN_STOP");
        writer.shutdown();
    }

    /** One client-thread read pass. Each part that cannot be read becomes null, never empty. */
    private DeathKeepCaptureMachine.WindowRead read(String accountKey) {
        int[][] items = container(DeathKeepDecoder.INV_DEATHKEEP_ITEMS);
        int[][] markers = container(DeathKeepDecoder.INV_DIANGO_HOLS_SACK);
        List<DeathKeepCapture.Drawn> drawn = new ArrayList<>();
        Map<String, String> headers = new LinkedHashMap<>();
        boolean sectionsReadable = true;
        for (int s = 0; s < SECTIONS.length; s++) {
            Widget section = client.getWidget(SECTIONS[s]);
            if (section == null) { sectionsReadable = false; continue; }
            if (section.isHidden()) continue; // proc 975 hides empty sections
            Widget[] children = section.getDynamicChildren();
            if (children == null) continue;
            int index = 0;
            for (Widget child : children) {
                if (child == null) continue;
                if (child.getItemId() > 0) {
                    String raw = DeathKeepDecoder.checkText(child.getOnOpListener());
                    drawn.add(new DeathKeepCapture.Drawn(SECTION_NAMES[s], index++, child.getItemId(), child.getItemQuantity(),
                        child.getBorderType(), raw, DeathKeepDecoder.plain(raw), DeathKeepDecoder.checkKind(raw)));
                } else {
                    String t = child.getText();
                    if (t != null && !t.isBlank()) headers.put(SECTION_NAMES[s], t);
                }
            }
        }
        List<DeathKeepCapture.Slot> inventory = slots(INVENTORY), equipment = slots(EQUIPMENT);
        int bonds = 0;
        if (inventory != null)
            for (DeathKeepCapture.Slot sl : inventory)
                if (sl.itemId() == DeathKeepCategory.BOND || sl.itemId() == DeathKeepCategory.BOND_UNTRADEABLE) bonds += sl.quantity();
        List<String> worlds = null;
        try { worlds = new ArrayList<>(); for (var w : client.getWorldType()) worlds.add(w.name()); }
        catch (RuntimeException unavailable) { worlds = null; }
        Integer revision;
        try { revision = client.getRevision(); } catch (RuntimeException unavailable) { revision = null; }
        return new DeathKeepCaptureMachine.WindowRead(accountKey, items, markers, sectionsReadable ? drawn : null, headers,
            text(client.getWidget(DeathKeepDecoder.VALUE)), inventory, equipment, bonds,
            varbit(DeathKeepDecoder.VARBIT_IRONMAN), varbit(DeathKeepDecoder.VARBIT_HC_MAIN), worlds, revision,
            RECORDER_VERSION, System.currentTimeMillis());
    }

    private int[][] container(int id) {
        ItemContainer c;
        try { c = client.getItemContainer(id); } catch (RuntimeException unavailable) { return null; }
        if (c == null) return null;
        Item[] items = c.getItems();
        int[][] out = new int[items.length][];
        for (int i = 0; i < items.length; i++) out[i] = items[i] == null ? new int[]{-1, 0} : new int[]{items[i].getId(), items[i].getQuantity()};
        return out;
    }

    private List<DeathKeepCapture.Slot> slots(int id) {
        int[][] raw = container(id);
        if (raw == null) return null;
        List<DeathKeepCapture.Slot> out = new ArrayList<>();
        for (int i = 0; i < raw.length; i++) if (raw[i][0] > 0) out.add(new DeathKeepCapture.Slot(i, raw[i][0], raw[i][1]));
        return out;
    }

    private Integer varbit(int id) {
        try { return client.getVarbitValue(id); } catch (RuntimeException unavailable) { return null; }
    }

    private static String text(Widget w) { return w == null ? null : w.getText(); }

    private int tick() {
        try { return client.getTickCount(); } catch (RuntimeException unavailable) { return 0; }
    }
}
