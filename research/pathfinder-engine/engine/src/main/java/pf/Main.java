package pf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Main {
    public static final int REQUEST_LIMIT = 2_000_000;

    private Main() {}

    static byte[] catalogBytes() throws IOException {
        try (InputStream in = Main.class.getResourceAsStream("/catalog.json")) {
            if (in == null) throw new IOException("catalog unavailable");
            return in.readAllBytes();
        }
    }

    static Catalog catalog() throws IOException { return new Catalog(Json.parseObject(new String(catalogBytes(), StandardCharsets.UTF_8))); }

    static String digest(byte[] bytes) {
        try {
            StringBuilder result = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes)) result.append(String.format("%02x", value & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static void main(String[] args) throws IOException {
        try {
            if (args.length == 1 && args[0].equals("catalog-sha")) {
                System.out.println(digest(catalogBytes()));
                return;
            }
            if (args.length == 1 && args[0].equals("receipt")) {
                // stdin: {"frame": pathfinder.engine.account/1, "receipt": pathfinder.engine.receipt/1}
                Map<String, Object> request = Json.parseObject(new String(readRequest(), StandardCharsets.UTF_8));
                byte[] bytes = catalogBytes();
                Catalog catalog = new Catalog(Json.parseObject(new String(bytes, StandardCharsets.UTF_8)));
                Map<String, Object> result = new LinkedHashMap<>(new Ledger(catalog)
                        .apply(Catalog.object(request.get("frame")), Catalog.object(request.get("receipt"))).json());
                result.put("catalogSha256", digest(bytes));
                System.out.println(Json.write(result));
                return;
            }
            if (args.length != 2 || !args[0].equals("plan"))
                throw new IllegalArgumentException("usage: plan GOAL_ID < snapshot.json | receipt < request.json | catalog-sha");
            Map<String, Object> input = Json.parseObject(new String(readRequest(), StandardCharsets.UTF_8));
            byte[] bytes = catalogBytes();
            Catalog catalog = new Catalog(Json.parseObject(new String(bytes, StandardCharsets.UTF_8)));
            if ("pathfinder.account/1".equals(input.get("schema"))) input = LegacySnapshot.convert(input, catalog);
            Planner.Result plan = new Planner(catalog).plan(new Snapshot(input), args[1]);
            Map<String, Object> result = new LinkedHashMap<>(plan.json());
            result.put("catalogSha256", digest(bytes));
            System.out.println(Json.write(result));
        } catch (IllegalArgumentException | ArithmeticException ex) {
            System.err.println(ex.getMessage());
            System.exit(2);
        }
    }

    private static byte[] readRequest() throws IOException {
        byte[] body = System.in.readNBytes(REQUEST_LIMIT + 1);
        if (body.length > REQUEST_LIMIT) throw new IllegalArgumentException("request too large");
        return body;
    }

    static Map<String, Object> read(Path path) throws IOException { return Json.parseObject(Files.readString(path)); }
}
