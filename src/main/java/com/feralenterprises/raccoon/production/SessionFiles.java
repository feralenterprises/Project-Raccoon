package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.fixture.ImportedLoot;
import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import gg.feral.burrow.core.CompletedSessionHistory;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import net.runelite.client.util.Filepath;

final class SessionFiles implements BurrowActivityFeed.SessionFiles, CompletedSessionHistory.Storage {
	private static final int MAX_SESSION_BYTES = 64 * 1024 * 1024;
	private final Filepath directory;
	private final AccountFiles files;
	private String salt;

	SessionFiles(Filepath directory) {
		this.directory = directory;
		this.files = new AccountFiles(directory);
	}

	@Override public CompletedSessionHistory open(String account) throws IOException {
		if (salt == null) {
			String name = "install-salt.txt";
			files.merge(name, 128, previous -> {
				if (previous != null && new String(previous, StandardCharsets.UTF_8).trim().matches("[0-9a-f]{32}"))
					return previous;
				return UUID.randomUUID().toString().replace("-", "").getBytes(StandardCharsets.UTF_8);
			});
			salt = read(name).trim();
		}
		return CompletedSessionHistory.open(this, salt, account);
	}

	@Override public byte[] mergeActivity(String account, java.util.function.UnaryOperator<byte[]> update) throws IOException {
		if (!account.matches("live-[0-9a-f]{12}")) throw new IOException("account");
		String name = account + ".activity-totals.tsv";
		int limit = 8 * 1024 * 1024;
		if (update != null) files.merge(name, limit, previous -> update.apply(previous));
		return files.read(name, limit);
	}

	@Override public List<ImportedLoot> readLoot(String account) throws IOException {
		return RuneLiteLootArchive.decode(files.read(RuneLiteLootArchive.storageName(account), RuneLiteLootArchive.maximumBytes()));
	}

    @Override public java.time.Instant lootUpdated(String account) throws IOException {
        return RuneLiteLootArchive.lastUpdated(files.read(RuneLiteLootArchive.storageName(account), RuneLiteLootArchive.maximumBytes()));
    }

	@Override public void writeLoot(String account, RuneLiteLootArchive.Preview preview) throws IOException {
		files.merge(RuneLiteLootArchive.storageName(account), RuneLiteLootArchive.maximumBytes(),
			previous -> RuneLiteLootArchive.encodeConfirmed(account, preview, previous));
	}

	@Override public boolean exists(String name) { return directory.joinSegment(name).exists(); }
	@Override public boolean isFile(String name) { return directory.joinSegment(name).isFile(); }

	@Override public String read(String name) throws IOException {
		byte[] bytes = files.read(name, MAX_SESSION_BYTES);
		if (bytes == null) throw new java.nio.file.NoSuchFileException(name);
		return new String(bytes, StandardCharsets.UTF_8);
	}

	@Override public void replace(String name, String content, String backup) throws IOException {
		directory.createDirectories();
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_SESSION_BYTES) throw new IOException("session archive too large");
		Filepath temp = directory.createTempFile("tpt-session-", ".tmp");
		try {
			temp.write(bytes);
			try (FileChannel channel = temp.openFileChannel(StandardOpenOption.WRITE)) { channel.force(true); }
			Filepath target = directory.joinSegment(name);
			if (backup != null && target.isFile()) target.copyTo(directory.joinSegment(backup), StandardCopyOption.REPLACE_EXISTING);
			temp.moveTo(target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			temp.deleteIfExists();
		}
	}

	@Override public void delete(String name) throws IOException { directory.joinSegment(name).deleteIfExists(); }
	@Override public void rename(String from, String to) throws IOException { directory.joinSegment(from).moveTo(directory.joinSegment(to)); }
}
