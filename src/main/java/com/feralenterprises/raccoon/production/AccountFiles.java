package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import net.runelite.client.util.Filepath;

/** The install's account records live solely under its RuneLite-managed plugin directory. */
final class AccountFiles implements AccountStore.RecordFiles {
	private final Filepath root;

	AccountFiles(Filepath root) { this.root = root; }

	@Override public Reader open(String name) throws IOException {
		try {
			return root.joinSegment(name).openReader();
		} catch (NoSuchFileException e) {
			return null;
		}
	}

	byte[] read(String name, int limit) throws IOException {
		try (InputStream stream = root.joinSegment(name).openInputStream()) {
			byte[] bytes = stream.readNBytes(limit + 1);
			if (bytes.length > limit) throw new IOException("account record too large");
			return bytes;
		} catch (NoSuchFileException e) {
			return null;
		}
	}

	void replace(String name, byte[] bytes) throws IOException {
		root.createDirectories();
		Filepath temp = root.createTempFile("account-", ".tmp");
		try {
			temp.write(bytes);
			temp.moveTo(root.joinSegment(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} finally {
			temp.deleteIfExists();
		}
	}

	interface Merge { byte[] apply(byte[] previous) throws IOException; }

	boolean merge(String name, int limit, Merge update) throws IOException {
		root.createDirectories();
		Filepath guard = root.joinSegment(name + ".lock");
		try (FileChannel channel = guard.openFileChannel(StandardOpenOption.CREATE, StandardOpenOption.WRITE);
		     FileLock lock = channel.tryLock()) {
			if (lock == null) throw new IOException("account record busy");
			byte[] previous = read(name, limit);
			byte[] next = update.apply(previous);
			if (next == null && previous == null) return false;
			if (next == null) throw new IOException("missing replacement");
			if (next.length > limit) throw new IOException("account record too large");
			if (Arrays.equals(previous, next)) return false;
			replace(name, next);
			return true;
		} catch (OverlappingFileLockException e) {
			throw new IOException("account record busy", e);
		}
	}

	@Override public void replace(String name, Properties properties) throws IOException {
		root.createDirectories();
		Filepath temp = root.createTempFile("account-", ".tmp");
		try {
			try (Writer writer = temp.openWriter()) {
				properties.store(writer, "Trash Panda Tracker account observations");
			}
			temp.moveTo(root.joinSegment(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} finally {
			temp.deleteIfExists();
		}
	}
}
