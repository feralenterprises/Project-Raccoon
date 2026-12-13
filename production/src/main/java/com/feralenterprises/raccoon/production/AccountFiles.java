package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import java.io.IOException;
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
