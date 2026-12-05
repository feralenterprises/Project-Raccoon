package pf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;

/**
 * PF-E04-PREP: isolated entry point for the numeric-only artifact ({@code pathfinder.numeric/1}, planning only).
 * stdin: one request; stdout: one response. Depends only on Numeric, XpTable, Values and Json, and on the bundled
 * project-authored methods file. The legacy {@code pathfinder-engine.jar numeric} command calls {@link #reply}, so both
 * entry points produce identical bytes.
 */
public final class NumericMain {
    /** Same request ceiling as the legacy entry point (Main.REQUEST_LIMIT). */
    static final int REQUEST_LIMIT = 2_000_000;
    static final String METHODS_RESOURCE = "/numeric/firemaking-owned-stock.json";

    private NumericMain() {}

    static String digest(byte[] bytes) {
        try {
            StringBuilder result = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes)) result.append(String.format("%02x", value & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static Numeric planner() throws IOException {
        byte[] methods;
        try (InputStream in = NumericMain.class.getResourceAsStream(METHODS_RESOURCE)) {
            if (in == null) throw new IOException("numeric methods unavailable");
            methods = in.readAllBytes();
        }
        return new Numeric(Json.parseObject(new String(methods, StandardCharsets.UTF_8)), digest(methods));
    }

    /** One request body to one response line (without the trailing newline). */
    static String reply(byte[] request) throws IOException {
        Numeric planner = planner();
        Map<String, Object> reply;
        try {
            reply = planner.handle(Json.parseObject(new String(request, StandardCharsets.UTF_8)));
        } catch (IllegalArgumentException | ArithmeticException parse) {
            reply = Numeric.error(null, "MALFORMED", parse.getMessage());
        }
        return Json.write(reply);
    }

    static byte[] readRequest() throws IOException {
        byte[] body = System.in.readNBytes(REQUEST_LIMIT + 1);
        if (body.length > REQUEST_LIMIT) throw new IllegalArgumentException("request too large");
        return body;
    }

    public static void main(String[] args) throws IOException {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
        try {
            // No argument, or "numeric" for drop-in compatibility with `pathfinder-engine.jar numeric`.
            if (!(args.length == 0 || (args.length == 1 && args[0].equals("numeric"))))
                throw new IllegalArgumentException("usage: [numeric] < request.json");
            System.out.println(reply(readRequest()));
        } catch (IllegalArgumentException | ArithmeticException ex) {
            System.err.println(ex.getMessage());
            System.exit(2);
        }
    }
}
