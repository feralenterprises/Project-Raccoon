package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.PrePotRoutine.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplySubstitutes;
import java.util.*;

/** Campsite supplies are instructions, never bank holdings or withdrawal targets. */
final class MoonSupplies {
    private MoonSupplies() {}
    static boolean applies(String boss) {
        return BossRegistry.find(boss).map(e -> e.group() == BossRegistry.Group.MOONS).orElse(false);
    }

    private static boolean possible(AccountContext ctx) {
        return ctx.membersEquipmentAllowedFor("Blood Moon") && !"NOT_STARTED".equals(ctx.questStates().get("Perilous Moons"));
    }

    static boolean localPotion(AccountContext ctx) {
        return possible(ctx) && ctx.level("Herblore", 38) == AccountContext.Check.MET;
    }

    private static boolean food(AccountContext ctx, String skill) {
        return possible(ctx) && ctx.level("Cooking", 30) == AccountContext.Check.MET
            && ctx.level(skill, 20) == AccountContext.Check.MET;
    }

    static Routine routine(String boss, String method, AccountContext ctx) {
        boolean lizard = food(ctx, "Hunter"), bream = food(ctx, "Fishing");
        String meal;
        if (lizard && bream) {
            int cook = ctx.levelOf("Cooking") / 3;
            int liz = Math.min(cook, ctx.levelOf("Hunter") / 2);
            int fish = Math.min(cook, ctx.levelOf("Fishing") / 3);
            meal = liz == fish ? "Cook moss lizards or bream. Both heal equally at your levels."
                : liz > fish ? "Catch and cook moss lizards. They heal more than bream at your levels."
                             : "Net and cook bream. They heal more than moss lizards at your levels.";
        } else if (lizard) meal = "Catch and cook moss lizards (20 Hunter, 30 Cooking).";
        else if (bream) meal = "Net and cook bream (20 Fishing, 30 Cooking).";
        else meal = "Bring food. Local cooking needs 30 Cooking and either 20 Hunter or 20 Fishing. Check access and levels.";
        String potion = localPotion(ctx)
            ? "Crush moonlight grubs and mix the paste with water vials (38 Herblore). Restore prayer and boost melee inside."
            : "Bring prayer restoration and consider a melee boost. Verify 38 Herblore and camp access for moonlight potions.";
        return new Routine(boss, method, "Melee", List.of(
            instruction(1, "Neypotzli camp", "Confirm quest access. Consider an escape teleport. Leave space for supplies and take tools from camp crates."),
            instruction(2, "Food", meal), instruction(3, "Moonlight potions", potion)), List.of());
    }

    private static Step instruction(int n, String label, String detail) {
        return new Step(n, Kind.CARRY, label, Stock.INSTRUCTION, 0, -1, 0, 0, 0, false, false, detail);
    }

    static void prepare(BestBankPlanner.Plan plan, AccountContext ctx, List<SupplyCell> cells,
                        Map<Integer,Integer> stock, int reserve, List<String> checks, List<String> options) {
        Routine route = routine(plan.boss(), plan.method(), ctx);
        for (Step step : route.steps()) options.add(step.label()+" · "+step.detail());
        if (!possible(ctx)) return;
        if ("Eclipse Moon".equals(plan.boss()) && cells.stream().noneMatch(c ->
                c.status()==SupplyStatus.SWITCH_OWNED && c.shown()!=null
                && WikiStrategyLoadouts.requiredSwitch(plan.boss(),plan.method(),c.shown().name())))
            checks.add("Eclipse clones · Use your main melee weapon if you lack a slow, hard-hitting switch.");
        // Small fallback budgets only. No implied dose count, healing requirement or trip duration.
        if (!localPotion(ctx)) {
            int packed = 0;
            while (packed < 2) {
                var choice = SupplySubstitutes.bestOwned(SupplyCatalog.PRAYER_POTION.primary().id(), stock);
                if (choice.isEmpty() || !put(cells, stock, choice.get().item(), reserve)) break;
                packed++;
            }
            checks.add(route.steps().get(2).detail()+" "+packed+" backup vial(s) packed.");
        }
        if (!food(ctx, "Hunter") && !food(ctx, "Fishing")) {
            int packed = 0;
            while (packed < 10) {
                var choice = SupplySubstitutes.bestFood(stock);
                if (choice.isEmpty() || !put(cells, stock, choice.get(), reserve)) break;
                packed++;
            }
            checks.add(route.steps().get(1).detail()+" "+packed+" backup food packed.");
        }
    }

    private static boolean put(List<SupplyCell> cells, Map<Integer,Integer> stock, SupplyCatalog.Item supply, int reserve) {
        int free = 0, at = -1;
        for (int i = cells.size()-1; i >= 0; i--)
            if (cells.get(i).status() == SupplyStatus.EMPTY) { free++; at = i; }
        if (free <= reserve) return false;
        Item one = new Item(supply.id(), supply.name(), 1);
        cells.set(at, new SupplyCell(one, one, SupplyStatus.STOCKED, "Backup while campsite supplies are unconfirmed"));
        stock.computeIfPresent(one.id(), (k,v) -> v == 1 ? null : v-1);
        return true;
    }
}
