package gg.feral.burrow.runelite.sandbox;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * TPT-SANDBOX-POC-01 isolation witness. Read-only METADATA of the real RuneLite profile and TPT folders
 * (file count, total bytes, a digest of relative path + size + modified time). It never opens a file, never
 * records names in the report and never writes anything. Equal before/after = the run did not touch them.
 */
final class RealProfileProbe {
	private final boolean present;
	private final long files;
	private final long bytes;
	private final long digest;
	public RealProfileProbe(boolean present, long files, long bytes, long digest) {
		this.present = present;
		this.files = files;
		this.bytes = bytes;
		this.digest = digest;
	}
	public boolean present() { return present; }
	public long files() { return files; }
	public long bytes() { return bytes; }
	public long digest() { return digest; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof RealProfileProbe)) return false;
		RealProfileProbe o = (RealProfileProbe) other;
		return present == o.present && files == o.files && bytes == o.bytes && digest == o.digest;
	}
	@Override public int hashCode() { return java.util.Objects.hash(present, files, bytes, digest); }
	@Override public String toString() { return "RealProfileProbe[" + "present=" + present + ", " + "files=" + files + ", " + "bytes=" + bytes + ", " + "digest=" + digest + "]"; }

    private static final List<String> WATCHED = List.of("profiles2", "trashpanda-tracker", "trashpanda-diagnostics",
        "settings.properties");

    static RealProfileProbe capture(Path realHome) {
        Path dir = realHome.resolve(".runelite");
        if (!Files.isDirectory(dir)) return new RealProfileProbe(false, 0, 0, 0);
        long files = 0, bytes = 0, digest = 17;
        for (String name : WATCHED) {
            Path p = dir.resolve(name);
            if (!Files.exists(p)) continue;
            try (Stream<Path> walk = Files.walk(p)) {
                for (Path f : (Iterable<Path>) walk.filter(Files::isRegularFile).sorted()::iterator) {
                    long size = Files.size(f), mtime = Files.getLastModifiedTime(f).toMillis();
                    files++;
                    bytes += size;
                    digest = digest * 31 + dir.relativize(f).toString().hashCode();
                    digest = digest * 31 + Long.hashCode(size);
                    digest = digest * 31 + Long.hashCode(mtime);
                    if (files > 20_000) break;
                }
            } catch (IOException | RuntimeException unreadable) {
                digest = digest * 31 + 1; // an unreadable tree still compares consistently
            }
        }
        return new RealProfileProbe(true, files, bytes, digest);
    }

    String summary() { return present ? files + " files compared" : "no real ~/.runelite folder"; }
}
