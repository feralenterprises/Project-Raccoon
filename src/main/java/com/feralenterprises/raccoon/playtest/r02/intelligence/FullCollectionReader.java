package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.MenuAction;
import net.runelite.api.StructComposition;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;

/** Local personal-log search capture, based on the cache and script signals from WikiSync's 1ff4ea06 pin. */
final class FullCollectionReader {
    static final int TRANSMIT = 4100, RESTORE = 2240;
    private static final int GROUPS = 2102, GROUP_LABEL = 682, GROUP_PAGES = 683;
    private static final int PAGE_LABEL = 689, PAGE_ITEMS = 690, REPLACEMENTS = 3721;
    private static final int MAX_ITEMS = 5000, MAX_PAGES = 500, MAX_MEMBERSHIPS = 7000, TIMEOUT = 12;

    private Catalogue catalogue;
    private final Set<Integer> obtained = new HashSet<>();
    private final Map<Integer, Integer> quantities = new LinkedHashMap<>();
    private final Set<Integer> conflictingQuantities = new HashSet<>();
    private int start = -1, last = -1, expected, total;
    private boolean invalid;

    boolean active() { return start >= 0; }

    void clear() {
        catalogue = null;
        obtained.clear();
        quantities.clear();
        conflictingQuantities.clear();
        start = last = -1;
        invalid = false;
    }

    private static boolean personalOpen(Client c) {
        Widget search = c.getWidget(InterfaceID.Collection.SEARCH_TOGGLE);
        return search != null && !search.isHidden() && NativeLogReaders.personalLog(c);
    }

    static int agreed(Client c, int varp) {
        int local = c.getVarpValue(varp);
        return local == c.getServerVarpValue(varp) ? local : -1;
    }

    /** Null indicates a started capture. Other results describe a refusal without replacing prior evidence. */
    String begin(Client c, int tick) {
        if (active()) return null;
        try {
            if (!personalOpen(c)) return "Open your personal Collection Log, then retry.";
            Widget searchView = c.getWidget(InterfaceID.Collection.CONTENT_SEARCH);
            if (searchView != null && !searchView.isHidden()) return "Close Collection Log Search, then retry.";
            expected = agreed(c, VarPlayerID.COLLECTION_COUNT);
            total = agreed(c, VarPlayerID.COLLECTION_COUNT_MAX);
            if (expected < 0 || total <= 0 || expected > total || total > MAX_ITEMS)
                return "Game totals are unavailable. Reopen your personal log and retry.";
            catalogue = catalogue(c);
            if (catalogue.items.size() != total) {
                clear();
                return "The local item catalogue and game total disagree.";
            }
            start = tick;
            c.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null);
            c.runScript(RESTORE);
            return null;
        } catch (RuntimeException unavailable) {
            clear();
            return "Collection Log data could not be read. Reopen your personal log and retry.";
        }
    }

    static final class Page {
        final String category, title;
        final Set<Integer> items;

        Page(String category, String title, Set<Integer> items) {
            this.category = category;
            this.title = title;
            this.items = Set.copyOf(items);
        }
    }

    static final class Catalogue {
        final Set<Integer> items;
        final Map<String, Page> pages;

        Catalogue(Set<Integer> items, Map<String, Page> pages) {
            this.items = Set.copyOf(items);
            this.pages = Map.copyOf(pages);
        }

        Map<String, Object> complete(Set<Integer> obtained, Map<Integer, Integer> quantities, int expected, int total, boolean witnessed) {
            Map<String, Object> rows = new LinkedHashMap<>(FullCollectionReader.complete(items, obtained, expected, total, witnessed));
            if (rows.isEmpty()) return Map.of();
            quantities.forEach((id, quantity) -> {
                if (quantity > 0 && obtained.contains(id)) rows.put("quantity:" + id, quantity);
            });
            pages.forEach((key, page) -> {
                String prefix = "cache-page:" + key + ":";
                rows.put(prefix + "title", page.title);
                rows.put(prefix + "category", page.category);
                rows.put(prefix + "listed", page.items.size());
                for (int id : page.items) rows.put(prefix + "item:" + id, obtained.contains(id));
            });
            return Map.copyOf(rows);
        }
    }

    static Catalogue catalogue(Client c) {
        Map<Integer, Integer> replacements = new LinkedHashMap<>();
        EnumComposition replacementEnum = c.getEnum(REPLACEMENTS);
        if (replacementEnum == null || replacementEnum.getKeys() == null)
            throw new IllegalStateException("missing log replacements");
        int[] oldIds = replacementEnum.getKeys();
        if (oldIds.length > MAX_ITEMS) throw new IllegalStateException("too many replacements");
        for (int old : oldIds) {
            int replacement = replacementEnum.getIntValue(old);
            if (old <= 0 || replacement <= 0 || replacements.putIfAbsent(old, replacement) != null)
                throw new IllegalStateException("invalid log replacement");
        }
        for (int replacement : replacements.values()) {
            if (replacements.containsKey(replacement)) throw new IllegalStateException("ambiguous log replacement");
        }

        Set<Integer> items = new HashSet<>();
        Map<String, Page> pages = new LinkedHashMap<>();
        int memberships = 0;
        int[] groups = values(c, GROUPS);
        if (groups.length == 0 || groups.length > 20) throw new IllegalStateException("bad log tabs");
        for (int group : groups) {
            StructComposition tab = struct(c, group);
            String category = label(tab, GROUP_LABEL);
            int[] children = values(c, tab.getIntValue(GROUP_PAGES));
            if (children.length == 0) throw new IllegalStateException("empty log group");
            for (int child : children) {
                String key = group + ":" + child;
                if (pages.containsKey(key)) continue;
                if (pages.size() >= MAX_PAGES) throw new IllegalStateException("too many log pages");
                StructComposition page = struct(c, child);
                Set<Integer> members = new LinkedHashSet<>();
                for (int id : values(c, page.getIntValue(PAGE_ITEMS))) {
                    if (id <= 0) throw new IllegalStateException("bad log item");
                    members.add(replacements.getOrDefault(id, id));
                }
                memberships += members.size();
                if (memberships > MAX_MEMBERSHIPS) throw new IllegalStateException("too many log memberships");
                pages.put(key, new Page(category, label(page, PAGE_LABEL), members));
                items.addAll(members);
                if (items.size() > MAX_ITEMS) throw new IllegalStateException("too many log items");
            }
        }
        return new Catalogue(items, pages);
    }

    private static StructComposition struct(Client c, int id) {
        StructComposition value = c.getStructComposition(id);
        if (id <= 0 || value == null) throw new IllegalStateException("missing log struct");
        return value;
    }

    private static String label(StructComposition value, int param) {
        String label = value.getStringValue(param);
        if (label == null || label.isBlank() || label.equalsIgnoreCase("null") || label.length() > 120)
            throw new IllegalStateException("missing log label");
        return label.strip();
    }

    private static int[] values(Client c, int id) {
        EnumComposition value = c.getEnum(id);
        int[] entries = value == null ? null : value.getIntVals();
        if (id <= 0 || entries == null || entries.length > MAX_ITEMS) throw new IllegalStateException("missing log enum");
        return entries;
    }

    void event(ScriptPreFired event, int tick) {
        if (!active() || event == null || event.getScriptId() != TRANSMIT) return;
        Object[] args = event.getScriptEvent() == null ? null : event.getScriptEvent().getArguments();
        if (args == null || args.length < 2 || !(args[1] instanceof Integer) ||
                !catalogue.items.contains((Integer) args[1])) {
            invalid = true;
            return;
        }
        int id = (Integer) args[1];
        last = tick;
        if (args.length > 2 && Integer.valueOf(0).equals(args[2])) return;
        obtained.add(id);
        // Script 4100 carries the displayed quantity in its second script parameter.
        if (args.length > 2 && args[2] instanceof Integer && (Integer) args[2] > 0 && !conflictingQuantities.contains(id)) {
            Integer quantity = (Integer) args[2];
            Integer previous = quantities.putIfAbsent(id, quantity);
            if (previous != null && !previous.equals(quantity)) {
                quantities.remove(id);
                conflictingQuantities.add(id);
            }
        }
        if (obtained.size() > expected) invalid = true;
    }

    static Map<String, Object> complete(Set<Integer> catalogue, Set<Integer> obtained, int expected, int total, boolean witnessed) {
        if (!witnessed || expected < 0 || total <= 0 || expected > total || catalogue.size() != total ||
                obtained.size() != expected || !catalogue.containsAll(obtained)) return Map.of();
        Map<String, Object> rows = new LinkedHashMap<>();
        for (int id : catalogue) rows.put("item:" + id, obtained.contains(id));
        rows.put("full:obtained", expected);
        rows.put("full:listed", total);
        return Map.copyOf(rows);
    }

    Map<String, Object> tick(Client c, int tick) {
        if (!active()) return Map.of();
        try {
            // Search can temporarily hide its own toggle. Fence the reading to the personal log at tick boundaries.
            if (invalid || !personalOpen(c) || tick - start > TIMEOUT) {
                clear();
                return Map.of();
            }
            if (last < 0 || tick - last < 2 || obtained.size() < expected) return Map.of();
            Map<String, Object> rows = Map.of();
            if (agreed(c, VarPlayerID.COLLECTION_COUNT) == expected && agreed(c, VarPlayerID.COLLECTION_COUNT_MAX) == total)
                rows = catalogue.complete(obtained, quantities, expected, total, true);
            clear();
            return rows;
        } catch (RuntimeException unavailable) {
            clear();
            return Map.of();
        }
    }
}
