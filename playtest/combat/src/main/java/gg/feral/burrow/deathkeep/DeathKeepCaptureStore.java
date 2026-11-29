package gg.feral.burrow.deathkeep;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * TPT-WILD-NATIVE-S1: writes captures to a private local folder, never to plugin resources or a repository.
 *
 * <p>Layout: {@code <root>/<accountKey>/<UTC time>-g<generation>.json} for COMPLETE captures and
 * {@code <root>/<accountKey>/diagnostic/...} for PARTIAL / UNKNOWN ones. Other states are never written.
 * The account key is a one-way digest, so the folder name does not reveal the RuneLite account hash.
 */
public final class DeathKeepCaptureStore {
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private final Path root;
    /** Diagnostics from the most recent load; contain filenames/reasons, never raw account keys or capture bodies. */
    public static final class LoadIssue {
	private final String file;
	private final String reason;
	public LoadIssue(String file, String reason) {
		this.file = file;
		this.reason = reason;
	}
	public String file() { return file; }
	public String reason() { return reason; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof LoadIssue)) return false;
		LoadIssue o = (LoadIssue) other;
		return java.util.Objects.equals(file, o.file) && java.util.Objects.equals(reason, o.reason);
	}
	@Override public int hashCode() { return java.util.Objects.hash(file, reason); }
	@Override public String toString() { return "LoadIssue[" + "file=" + file + ", " + "reason=" + reason + "]"; }
}
    private volatile List<LoadIssue> lastLoadIssues = List.of();

    public DeathKeepCaptureStore(Path root) { this.root = root; }

    public Path root() { return root; }
    public List<LoadIssue> lastLoadIssues() { return lastLoadIssues; }

    /** First 16 hex digits of SHA-256("tpt-deathkeep:" + hash). -1 (no account) gives null. */
    public static String accountKey(long accountHash) {
        if (accountHash == -1L) return null;
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                .digest(("tpt-deathkeep:" + accountHash).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }

    /** True when this state is stored at all. */
    public static boolean stored(DeathKeepCapture.State s) {
        return s == DeathKeepCapture.State.COMPLETE || s == DeathKeepCapture.State.PARTIAL || s == DeathKeepCapture.State.UNKNOWN;
    }

    /** Write atomically. Returns the file, or null when the state is not stored or there is no root/account. */
    public Path write(DeathKeepCapture c) throws IOException {
        if (root == null || c == null || !stored(c.state()) || c.context().accountKey() == null) return null;
        if (!c.context().accountKey().matches("[0-9a-f]{16}")) throw new IOException("bad account key");
        Path dir = root.resolve(c.context().accountKey());
        if (c.state() != DeathKeepCapture.State.COMPLETE) dir = dir.resolve("diagnostic");
        Files.createDirectories(dir);
        String name = NAME.format(Instant.ofEpochMilli(c.context().capturedAtMillis())) + "-g" + c.generation() + ".json";
        Path target = dir.resolve(name);
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, c.toJson(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    /**
     * TPT-WILD-NATIVE-S2/S3: this account's COMPLETE captures as evidence, oldest first. Diagnostics are never read.
     * Unreadable files are skipped, never guessed.
     */
    public List<DeathKeepObservation> loadObservations(String accountKey) {
        List<DeathKeepObservation> out = new ArrayList<>();
        List<LoadIssue> issues = new ArrayList<>();
        lastLoadIssues = List.of();
        if (root == null || accountKey == null || !accountKey.matches("[0-9a-f]{16}")) return out;
        Path dir = root.resolve(accountKey);
        if (!Files.isDirectory(dir)) return out;
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().endsWith(".json")).sorted().forEach(files::add);
        } catch (IOException | RuntimeException unreadable) {
            lastLoadIssues = List.of(new LoadIssue("", "CAPTURE_DIRECTORY_UNREADABLE"));
            return out;
        }
        for (Path f : files) {
            try {
                DeathKeepObservation o = DeathKeepObservation.fromJson(f.getFileName().toString(), Files.readString(f, StandardCharsets.UTF_8), accountKey);
                if (o != null) out.add(o);
            } catch (IOException | RuntimeException skipped) {
                String reason = "CAPTURE_ACCOUNT_MISMATCH".equals(skipped.getMessage())
                    ? "CAPTURE_ACCOUNT_MISMATCH" : "CAPTURE_UNREADABLE";
                issues.add(new LoadIssue(f.getFileName().toString(), reason));
            }
        }
        lastLoadIssues = List.copyOf(issues);
        return out;
    }
}
