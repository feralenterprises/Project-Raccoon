package gg.feral.burrow.deathkeep;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** TPT-WILD-NATIVE-S1: deterministic JSON for captures. Null stays null (UNKNOWN); nothing is defaulted. */
final class DeathKeepJson {
    private DeathKeepJson() {}

    static String write(DeathKeepCapture c) {
        StringBuilder b = new StringBuilder(4096);
        b.append("{\n");
        field(b, "schemaVersion", c.schemaVersion()); b.append(",\n");
        field(b, "kind", "TPT_NATIVE_DEATHKEEP_CAPTURE"); b.append(",\n");
        field(b, "evidence", "Read-only observation of the native Items Kept on Death window. Not an estimate."); b.append(",\n");
        field(b, "state", c.state().name()); b.append(",\n");
        key(b, "reasons"); strings(b, c.reasons()); b.append(",\n");
        field(b, "generation", c.generation()); b.append(",\n");
        DeathKeepCapture.Context x = c.context();
        key(b, "context"); b.append('{');
        field(b, "accountKey", x.accountKey()); b.append(',');
        field(b, "ironmanVarbit", x.ironmanVarbit()); b.append(',');
        field(b, "hcMainVarbit", x.hcMainVarbit()); b.append(',');
        key(b, "worldTypes"); strings(b, x.worldTypes()); b.append(',');
        field(b, "clientRevision", x.clientRevision()); b.append(',');
        field(b, "pluginVersion", x.pluginVersion()); b.append(',');
        key(b, "scriptsSeen"); b.append(x.scriptsSeen()); b.append(',');
        field(b, "capturedAtMillis", x.capturedAtMillis()); b.append(',');
        field(b, "tick", x.tick());
        b.append("},\n");
        DeathKeepCapture.Toggles t = c.toggles();
        key(b, "toggles"); b.append('{');
        field(b, "source", t.source().name()); b.append(',');
        field(b, "skullValue", t.skullValue()); b.append(',');
        field(b, "skulled", t.skulled()); b.append(',');
        field(b, "protectItem", t.protectItem()); b.append(',');
        field(b, "wildernessLevel", t.wildernessLevel()); b.append(',');
        field(b, "beyondLevel20", t.beyondLevel20()); b.append(',');
        field(b, "pvp", t.pvp()); b.append(',');
        field(b, "banner", t.banner()); b.append(',');
        field(b, "protectedCount", t.protectedCount()); b.append(',');
        key(b, "protectedIds"); b.append(t.protectedIds() == null ? "null" : t.protectedIds().toString());
        b.append("},\n");
        field(b, "itemsContainerPresent", c.itemsContainerPresent()); b.append(",\n");
        field(b, "markerContainerPresent", c.markerContainerPresent()); b.append(",\n");
        key(b, "entries"); b.append("[\n");
        for (int i = 0; i < c.entries().size(); i++) {
            DeathKeepCapture.Entry e = c.entries().get(i);
            b.append("  {");
            field(b, "slot", e.slot()); b.append(',');
            field(b, "itemId", e.itemId()); b.append(',');
            field(b, "quantity", e.quantity()); b.append(',');
            field(b, "markerId", e.markerId()); b.append(',');
            field(b, "markerQuantity", e.markerQuantity()); b.append(',');
            field(b, "category", e.category().name()); b.append(',');
            field(b, "section", e.category().section()); b.append(',');
            field(b, "changedForm", e.category().changedForm()); b.append(',');
            field(b, "perUnitValue", e.perUnitValue()); b.append(',');
            field(b, "entryFee", e.entryFee());
            b.append('}').append(i + 1 < c.entries().size() ? ",\n" : "\n");
        }
        b.append("],\n");
        key(b, "drawn"); b.append("[\n");
        for (int i = 0; i < c.drawn().size(); i++) {
            DeathKeepCapture.Drawn d = c.drawn().get(i);
            b.append("  {");
            field(b, "section", d.section()); b.append(',');
            field(b, "index", d.index()); b.append(',');
            field(b, "itemId", d.itemId()); b.append(',');
            field(b, "quantity", d.quantity()); b.append(',');
            field(b, "borderType", d.borderType()); b.append(',');
            field(b, "checkKind", d.checkKind().name()); b.append(',');
            field(b, "checkText", d.checkText()); b.append(',');
            field(b, "checkTextRaw", d.checkTextRaw());
            b.append('}').append(i + 1 < c.drawn().size() ? ",\n" : "\n");
        }
        b.append("],\n");
        key(b, "sectionHeaders"); b.append('{');
        Map<String, String> h = new TreeMap<>(c.sectionHeaders());
        int n = 0;
        for (var en : h.entrySet()) { if (n++ > 0) b.append(','); field(b, en.getKey(), en.getValue()); }
        b.append("},\n");
        key(b, "feeHeader"); b.append('{');
        field(b, "mode", c.feeHeader().mode().name()); b.append(',');
        field(b, "fee", c.feeHeader().fee());
        b.append("},\n");
        field(b, "feeFromMarkers", c.feeFromMarkers()); b.append(",\n");
        field(b, "valueTextRaw", c.valueTextRaw()); b.append(",\n");
        field(b, "guideRisk", c.guideRisk()); b.append(",\n");
        key(b, "inventory"); slots(b, c.inventory()); b.append(",\n");
        key(b, "equipment"); slots(b, c.equipment()); b.append(",\n");
        field(b, "bondsInInventory", c.bondsInInventory());
        b.append("\n}\n");
        return b.toString();
    }

    private static void slots(StringBuilder b, List<DeathKeepCapture.Slot> s) {
        if (s == null) { b.append("null"); return; }
        b.append('[');
        for (int i = 0; i < s.size(); i++) {
            if (i > 0) b.append(',');
            b.append("{\"slot\":").append(s.get(i).slot()).append(",\"itemId\":").append(s.get(i).itemId())
                .append(",\"quantity\":").append(s.get(i).quantity()).append('}');
        }
        b.append(']');
    }

    private static void strings(StringBuilder b, List<String> s) {
        if (s == null) { b.append("null"); return; }
        b.append('[');
        for (int i = 0; i < s.size(); i++) { if (i > 0) b.append(','); str(b, s.get(i)); }
        b.append(']');
    }

    private static void key(StringBuilder b, String k) { str(b, k); b.append(':'); }

    private static void field(StringBuilder b, String k, Object v) {
        key(b, k);
        if (v == null) b.append("null");
        else if (v instanceof String) str(b, (String) v);
        else b.append(v);
    }

    static void str(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch));
                    else b.append(ch);
            }
        }
        b.append('"');
    }
}
