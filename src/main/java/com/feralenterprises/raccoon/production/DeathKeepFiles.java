package com.feralenterprises.raccoon.production;

import gg.feral.burrow.deathkeep.DeathKeepCapture;
import gg.feral.burrow.deathkeep.DeathKeepObservation;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.client.util.Filepath;

/**
 * Items Kept on Death captures under the plugin's RuneLite data folder (ported from Project Burrow's capture store):
 * {@code <root>/<accountKey>/<UTC time>-g<generation>.json} for COMPLETE captures and {@code diagnostic/} for PARTIAL
 * or UNKNOWN ones. The account key is a one-way digest of the RuneLite account hash.
 */
final class DeathKeepFiles {
	private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
	private static final int MAX_CAPTURE_BYTES = 512 * 1024;
	private final Filepath root;

	DeathKeepFiles(Filepath root) { this.root = root; }

	/** First 16 hex digits of SHA-256("tpt-deathkeep:" + hash); null without an account. */
	static String accountKey(long accountHash) {
		if (accountHash == -1L) return null;
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(("tpt-deathkeep:" + accountHash).getBytes(StandardCharsets.UTF_8));
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < 8; i++) b.append(String.format("%02x", d[i]));
			return b.toString();
		} catch (NoSuchAlgorithmException e) {
			return null;
		}
	}

	static boolean stored(DeathKeepCapture.State s) {
		return s == DeathKeepCapture.State.COMPLETE || s == DeathKeepCapture.State.PARTIAL || s == DeathKeepCapture.State.UNKNOWN;
	}

	/** Writes atomically; false when the state is not stored or there is no account. */
	boolean write(DeathKeepCapture c) throws IOException {
		if (c == null || !stored(c.state()) || c.context().accountKey() == null) return false;
		if (!c.context().accountKey().matches("[0-9a-f]{16}")) throw new IOException("bad account key");
		Filepath dir = root.joinSegment(c.context().accountKey());
		if (c.state() != DeathKeepCapture.State.COMPLETE) dir = dir.joinSegment("diagnostic");
		dir.createDirectories();
		String name = NAME.format(Instant.ofEpochMilli(c.context().capturedAtMillis())) + "-g" + c.generation() + ".json";
		Filepath temp = dir.createTempFile("capture-", ".tmp");
		try {
			temp.write(c.toJson().getBytes(StandardCharsets.UTF_8));
			temp.moveTo(dir.joinSegment(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} finally {
			temp.deleteIfExists();
		}
		return true;
	}

	/** This account's COMPLETE captures, oldest first. Unreadable files are skipped, never guessed. */
	List<DeathKeepObservation> loadObservations(String accountKey) {
		List<DeathKeepObservation> out = new ArrayList<>();
		if (accountKey == null || !accountKey.matches("[0-9a-f]{16}")) return out;
		Filepath dir = root.joinSegment(accountKey);
		if (!dir.isDirectory()) return out;
		List<Filepath> files;
		try (Stream<Filepath> s = dir.walk(1)) {
			files = s.filter(f -> f.isFile() && f.getFileName().endsWith(".json")).sorted().collect(Collectors.toList());
		} catch (IOException | RuntimeException unreadable) {
			return out;
		}
		for (Filepath f : files) {
			try (InputStream in = f.openInputStream()) {
				byte[] bytes = in.readNBytes(MAX_CAPTURE_BYTES + 1);
				if (bytes.length > MAX_CAPTURE_BYTES) continue;
				DeathKeepObservation o = DeathKeepObservation.fromJson(f.getFileName(), new String(bytes, StandardCharsets.UTF_8), accountKey);
				if (o != null) out.add(o);
			} catch (IOException | RuntimeException skipped) { /* skipped: unreadable or another account's capture */ }
		}
		return out;
	}
}
