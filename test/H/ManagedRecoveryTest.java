package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.RuneLiteLootArchive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import net.runelite.client.util.Filepath;

/** Only test code obtains a new rooted handle. Production always receives getPluginDirectory(). */
public final class ManagedRecoveryTest {
	private static final String A = "live-0123456789ab", B = "live-abcdef012345";
	private static final String KEY = "drops_NPC_Zulrah";
	private static RuneLiteLootArchive.Preview preview(int quantity) {
		return RuneLiteLootArchive.inspect(Map.of(KEY,
			"{\"type\":\"NPC\",\"name\":\"Zulrah\",\"kills\":2,\"drops\":[995," + quantity + "]}"));
	}

	public static void main(String[] args) throws Exception {
		Path dir = Files.createTempDirectory("tpt-managed-test-");
		try {
			Filepath root = Filepath.Unchecked.getRooted(dir);
			SessionFiles store = new SessionFiles(root);
			store.writeLoot(A, preview(30).confirmed(A, () -> true));
			String key = RuneLiteLootArchive.storageName(A);
			AccountFiles files = new AccountFiles(root);
			byte[] preserved = files.read(key, 4096);
			if (preserved == null) throw new AssertionError();
			store.writeLoot(A, preview(30).confirmed(A, () -> true));
			try { store.writeLoot(A, preview(10).confirmed(A, () -> true)); throw new AssertionError(); }
			catch (IOException expected) { }
			try { store.writeLoot(B, preview(60).confirmed(A, () -> true)); throw new AssertionError(); }
			catch (IOException expected) { }
			try { store.writeLoot(A, preview(90).confirmed(A, () -> false)); throw new AssertionError(); }
			catch (IOException expected) { }
			try { files.merge(key, 4096, previous -> { throw new IOException("interrupted"); }); throw new AssertionError(); }
			catch (IOException expected) { }
			SessionFiles reopened = new SessionFiles(root);
			if (!Arrays.equals(preserved, files.read(key, 4096)) || !reopened.readLoot(B).isEmpty()
				|| reopened.readLoot(A).get(0).items().get(995) != 30L) throw new AssertionError();
			reopened.writeLoot(A, preview(55).confirmed(A, () -> true));
			if (store.readLoot(A).get(0).items().get(995) != 55L) throw new AssertionError();
			if (store.mergeActivity(A, old -> old) != null) throw new AssertionError("empty history");
			store.mergeActivity(A, old -> new byte[]{1,2});
			if (reopened.mergeActivity(B, null) != null || reopened.mergeActivity(A, null)[1] != 2)
				throw new AssertionError("activity scope");
			System.out.println("PASS RuneLite managed storage, failed write preservation, reopen and attribution");
		} finally {
			try (var paths = Files.walk(dir)) {
				for (Path path : (Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator) Files.delete(path);
			}
		}
	}
}
