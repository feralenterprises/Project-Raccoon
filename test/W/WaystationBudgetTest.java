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
