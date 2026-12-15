import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.Preview;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive.*;

public final class LootRecoveryTest {
    private static final String A = "live-0123456789ab", B = "live-abcdef012345";
    private static final String NPC = "drops_NPC_Zulrah", EVENT = "drops_EVENT_Zulrah";
    private static final String first = row("NPC", 2, "995,10,995,20,123,1");
    private static final String event = row("EVENT", 1, "995,1");
    private static int checks;

    private static String row(String type, int kills, String pairs) {
        return "{\"type\":\"" + type + "\",\"name\":\"Zulrah\",\"kills\":" + kills + ",\"drops\":[" + pairs + "]}";
    }
    private static Preview preview(String npc) { return inspect(Map.of(NPC, npc, EVENT, event)); }
    private static void check(boolean test) {
        if (!test) throw new AssertionError("check " + (checks + 1));
        checks++;
    }
    private interface Operation { void run() throws IOException; }
    private static void blocked(Operation operation) {
        try { operation.run(); throw new AssertionError("unsafe write " + (checks + 1)); }
        catch (IOException | IllegalArgumentException expected) { checks++; }
    }

    public static void main(String[] args) throws Exception {
        Preview before = preview(first);
        byte[] initial = encode(before, null);
        check(decode(initial).size() == 2);
        check(decode(initial).stream().anyMatch(r -> r.key().equals(NPC) && r.items().get(995) == 30));
        check(encode(before, initial) == initial);
        check(encode(preview(row("NPC", 2, "123,1,995,30")), initial) == initial);
        blocked(() -> encode(inspect(Map.of(NPC, first)), initial));
        Preview partial = inspect(Map.of(NPC, first, EVENT, "{"));
        check(partial.skipped() == 1);
        blocked(() -> encode(partial, initial));
        blocked(() -> encode(preview(row("NPC", 1, "995,30,123,1")), initial));
        blocked(() -> encode(preview(row("NPC", 3, "995,29,123,1")), initial));
        blocked(() -> encode(preview(row("NPC", 3, "995,40")), initial));
        blocked(() -> encode(preview(row("NPC", 3, "995")), initial));
        blocked(() -> encode(inspect(Map.of()), initial));
        blocked(() -> encode(before, new byte[]{(byte) 0xff}));
        blocked(() -> encode(before, "bad=row".getBytes(StandardCharsets.UTF_8)));
        byte[] doubled = Arrays.copyOf(initial, initial.length * 2);
        System.arraycopy(initial, 0, doubled, initial.length, initial.length);
        blocked(() -> encode(before, doubled));
        Preview grown = preview(row("NPC", 3, "995,40,123,1"));
        Preview confirmed = grown.confirmed(A, () -> true);
        blocked(() -> encodeConfirmed(B, confirmed, initial));
        blocked(() -> encodeConfirmed(A, grown, initial));
        blocked(() -> encodeConfirmed(A, grown.confirmed(A, () -> false), initial));
        AtomicInteger calls = new AtomicInteger();
        blocked(() -> encodeConfirmed(A, grown.confirmed(A, () -> calls.incrementAndGet() == 1), initial));
        check(calls.get() == 2);
        byte[] updated = encodeConfirmed(A, confirmed, initial);
        check(decode(updated).stream().anyMatch(r -> r.key().equals(NPC) && r.encounters() == 3 && r.items().get(995) == 40));
        blocked(() -> encodeConfirmed(A, before.confirmed(A, () -> true), updated));
        check(encodeConfirmed(A, confirmed, updated) == updated);
        var dir = Files.createTempDirectory("tpt-loot-");
        try {
            save(dir, A, before);
            byte[] saved = Files.readAllBytes(dir.resolve(storageName(A)));
            blocked(() -> save(dir, A, partial));
            check(Arrays.equals(saved, Files.readAllBytes(dir.resolve(storageName(A)))));
            check(load(dir, A).size() == 2);
            check(load(dir, B).isEmpty());
        } finally {
            Files.deleteIfExists(dir.resolve(storageName(A)));
            Files.deleteIfExists(dir);
        }
        System.out.println("Loot recovery passed " + checks + " checks");
    }
}
