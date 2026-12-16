package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.ui.waystation.KitValidator;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/** Owner-approved 384 KiB Waystation runtime art budget (TPT-WINDOWS-FINAL-001). */
public final class WaystationBudgetTest {
    public static void main(String[] args) {
        if (KitValidator.HARD_BUDGET_BYTES != 393_216) throw new AssertionError("Approved budget must be 393216 B");
        var kit = BundledLook.waystation();
        if (kit == null || !kit.ready()) throw new AssertionError("Packaged kit not ready: " + (kit == null ? "null" : kit.errors()));
        if (!kit.kit.has("stone-woodland-wall")) throw new AssertionError("Missing woodland wall");
        java.awt.image.BufferedImage painted = new java.awt.image.BufferedImage(225, 740, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = painted.createGraphics();
        try { kit.woodlandBacking(g, 0, 0, 225, 740); kit.railBacking(g, 0, 0, 38, 740); }
        finally { g.dispose(); }
        if ((painted.getRGB(200, 700) >>> 24) == 0 || (painted.getRGB(10, 700) >>> 24) == 0)
            throw new AssertionError("Woodland paint left blank pixels");
        if (painted.getRGB(100, 10) == painted.getRGB(100, 138)
                && painted.getRGB(129, 20) == painted.getRGB(129, 148))
            throw new AssertionError("Old 128-pixel repeating field");
        for (String w : kit.warnings())
            if (w.startsWith("W_BUDGET")) throw new AssertionError("Approved budget still reported as pending: " + w);
        JsonObject m = new JsonParser().parse("{\"totals\":{\"budgetBytes\":393216}}").getAsJsonObject();
        List<String> warn = new ArrayList<>();
        if (!KitValidator.budget(m, 393_216, warn).isEmpty() || !warn.isEmpty()) throw new AssertionError("393216 B must load cleanly");
        if (KitValidator.budget(m, 393_217, warn).isEmpty()) throw new AssertionError("393217 B must be refused");
        JsonObject none = new JsonParser().parse("{}").getAsJsonObject();
        if (KitValidator.budget(none, 393_217, new ArrayList<>()).isEmpty()) throw new AssertionError("Missing totals must not widen the cap");
        System.out.println("PASS approved 393216 B Waystation budget, refusal above it, no pending-decision warning");
    }
}
