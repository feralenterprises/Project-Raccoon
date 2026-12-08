package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneScapeProfile;
import net.runelite.client.config.RuneScapeProfileType;

/** Explicit read-only snapshot of RuneLite's selected, uniquely authenticated standard profile. */
final class RuneLiteLootImport {
    private static final String GROUP = "loottracker";
    private final Client client;
    private final ClientThread thread;
    private final ConfigManager config;
    private final LongSupplier fence;
    /** EDT only. */
    private boolean pending;

    RuneLiteLootImport(Client client, ClientThread thread, ConfigManager config, LongSupplier fence) {
        this.client = client;
        this.thread = thread;
        this.config = config;
        this.fence = fence;
    }

    private JDialog dialog;

    void invalidate() {
        SwingUtilities.invokeLater(() -> { if (dialog != null) dialog.dispose(); });
    }

    void request(ActivityFeed feed, String account, Component parent) {
        if (pending) return;
        pending = true;
        thread.invokeLater(() -> {
            Capture first = capture(account);
            if (first == null) {
                SwingUtilities.invokeLater(() -> done(parent, "Loot Tracker is unavailable for the active profile."));
                return;
            }
            feed.previewLoot(account, first.rows, preview -> {
                if (!parent.isShowing() || fence.getAsLong() != first.fence) { pending = false; return; }
                if (preview == null || preview.rows().isEmpty()) {
                    done(parent, "No supported NPC or event loot sources are available to import.");
                    return;
                }
                JOptionPane confirm = new JOptionPane(
                    "Import " + preview.rows().size() + " retained Loot Tracker sources?\n"
                        + preview.skipped() + " unsupported or unreadable sources will be skipped.\n"
                        + "This replaces the previous import and keeps RuneLite settings and Raccoon sessions intact.",
                    JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
                showDialog(parent, confirm);
                if (!Integer.valueOf(JOptionPane.OK_OPTION).equals(confirm.getValue())
                        || first.fence != fence.getAsLong()) { pending = false; return; }
                thread.invokeLater(() -> {
                    Capture next = capture(account);
                    if (next == null || first.fence != next.fence || !first.profile.equals(next.profile)
                            || !first.rows.equals(next.rows)) {
                        SwingUtilities.invokeLater(() -> done(parent, "The profile or its loot changed. Start a fresh import."));
                        return;
                    }
                    feed.saveLoot(account, preview, () -> fence.getAsLong() == first.fence, ok -> done(parent,
                        ok ? "Retained Loot Tracker sources imported." : "The import could not be saved."));
                });
            });
        });
    }

    private void done(Component parent, String message) {
        pending = false;
        if (parent.isShowing()) showDialog(parent, new JOptionPane(message, JOptionPane.INFORMATION_MESSAGE));
    }

    private void showDialog(Component parent, JOptionPane content) {
        JDialog shown = content.createDialog(parent, "Import RuneLite loot");
        dialog = shown;
        try { shown.setVisible(true); }
        finally { shown.dispose(); if (dialog == shown) dialog = null; }
    }

    static boolean persistentWorld(Client client) {
        java.util.EnumSet<WorldType> world = client.getWorldType();
        return world != null && !world.contains(WorldType.SEASONAL) && !world.contains(WorldType.TOURNAMENT_WORLD)
            && !world.contains(WorldType.BETA_WORLD) && !world.contains(WorldType.DEADMAN) && !world.contains(WorldType.NOSAVE_MODE);
    }

    private Capture capture(String account) {
        try {
            long observedFence = fence.getAsLong();
            if (config == null || client.getGameState() != GameState.LOGGED_IN || !persistentWorld(client)) return null;
            long hash = client.getAccountHash();
            if (hash == -1 || !LiveObservation.accountKey(hash).equals(account)) return null;
            String profile = config.getRSProfileKey();
            if (profile == null) return null;
            List<RuneScapeProfile> profiles = config.getRSProfiles();
            int matches = 0;
            for (RuneScapeProfile candidate : profiles) {
                if (candidate.getAccountHash() == hash && candidate.getType() == RuneScapeProfileType.STANDARD) {
                    if (!profile.equals(candidate.getKey())) return null;
                    matches++;
                }
            }
            if (matches != 1) return null;
            List<String> keys = config.getRSProfileConfigurationKeys(GROUP, profile, "drops_");
            if (keys.size() > RuneLiteLootArchive.MAX_SOURCES) return null;
            Map<String, String> rows = new LinkedHashMap<>();
            long chars = 0;
            for (String key : keys) {
                String json = config.getConfiguration(GROUP, profile, key);
                if (json == null) return null;
                chars += (long) key.length() + json.length();
                if (chars > RuneLiteLootArchive.MAX_TOTAL_CHARS) return null;
                if (rows.putIfAbsent(key, json) != null) return null;
            }
            if (observedFence != fence.getAsLong() || client.getGameState() != GameState.LOGGED_IN ||
                    client.getAccountHash() != hash || !profile.equals(config.getRSProfileKey())) return null;
            return new Capture(observedFence, profile, Map.copyOf(rows));
        } catch (RuntimeException unsupported) {
            return null;
        }
    }

    private static final class Capture {
        final long fence;
        final String profile;
        final Map<String, String> rows;

        Capture(long fence, String profile, Map<String, String> rows) {
            this.fence = fence;
            this.profile = profile;
            this.rows = rows;
        }
    }
}
