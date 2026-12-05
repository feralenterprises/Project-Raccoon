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

    static byte[] modelBytes() throws IOException {
        try (InputStream in = Main.class.getResourceAsStream("/action-model.json")) {
            if (in == null) throw new IOException("action model unavailable");
            return in.readAllBytes();
        }
    }

    /** PF-01d: the action model, validated against the packaged catalog. */
    static ActionModel model(Catalog catalog, byte[] catalogBytes) throws IOException {
        return new ActionModel(Json.parseObject(new String(modelBytes(), StandardCharsets.UTF_8)), catalog, digest(catalogBytes));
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
        // PF-01d (PF01D-F2): JSON on stdout is UTF-8 whatever the platform locale; the default charset turned
        // non-ASCII labels into '?' under C/POSIX locales.
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
        try {
            if (args.length == 1 && args[0].equals("catalog-sha")) {
                System.out.println(digest(catalogBytes()));
                return;
            }
            if (args.length == 1 && args[0].equals("action-model-sha")) {
                System.out.println(digest(modelBytes()));
                return;
            }
            if (args.length == 1 && args[0].equals("interface")) {
                // stdin: one pathfinder.interface/1 message; stdout: one pathfinder.interface/1 message (exit 0 even for ERROR).
                byte[] bytes = catalogBytes();
                Catalog catalog = new Catalog(Json.parseObject(new String(bytes, StandardCharsets.UTF_8)));
                Interface api = new Interface(catalog, model(catalog, bytes), digest(bytes), digest(modelBytes()));
                Map<String, Object> reply;
                try {
                    reply = api.handle(Json.parseObject(new String(readRequest(), StandardCharsets.UTF_8)));
                } catch (IllegalArgumentException | ArithmeticException parse) {
                    reply = Interface.error(null, "MALFORMED", parse.getMessage());
                }
                System.out.println(Json.write(reply));
                return;
            }
            if (args.length == 1 && args[0].equals("numeric")) {
                // PF-E03: isolated pathfinder.numeric/1 planner (planning only); stdin one request, stdout one response.
                byte[] methods;
                try (InputStream in = Main.class.getResourceAsStream("/numeric/firemaking-owned-stock.json")) {
                    if (in == null) throw new IOException("numeric methods unavailable");
                    methods = in.readAllBytes();
                }
                Numeric planner = new Numeric(Json.parseObject(new String(methods, StandardCharsets.UTF_8)), digest(methods));
                Map<String, Object> reply;
                try {
                    reply = planner.handle(Json.parseObject(new String(readRequest(), StandardCharsets.UTF_8)));
                } catch (IllegalArgumentException | ArithmeticException parse) {
                    reply = Numeric.error(null, "MALFORMED", parse.getMessage());
                }
                System.out.println(Json.write(reply));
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
                throw new IllegalArgumentException("usage: plan GOAL_ID < snapshot.json | receipt < request.json | interface < message.json | numeric < request.json | catalog-sha | action-model-sha");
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
