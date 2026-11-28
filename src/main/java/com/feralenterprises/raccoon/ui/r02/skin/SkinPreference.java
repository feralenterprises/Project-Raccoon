package com.feralenterprises.raccoon.ui.r02.skin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/**
 * The persisted skin choice: one small properties file in the plugin's own profile folder. A missing, unreadable or
 * unknown value means Classic Burrow. Writes are atomic (temporary file, then move).
 */
public final class SkinPreference {
	public static final String FILE = "raccoon-skin.properties";
	private final Path file;

	public SkinPreference(Path folder) { this.file = folder.resolve(FILE); }

	public String load() {
		if (!Files.isRegularFile(file)) return SkinPack.CLASSIC;
		Properties p = new Properties();
		try (InputStream in = Files.newInputStream(file)) { p.load(in); } catch (IOException | IllegalArgumentException e) { return SkinPack.CLASSIC; }
		String id = p.getProperty("skin", SkinPack.CLASSIC).trim();
		return SkinPack.ID.matcher(id).matches() ? id : SkinPack.CLASSIC;
	}

	public void save(String id) throws IOException {
		Properties p = new Properties();
		p.setProperty("skin", id);
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(FILE + ".tmp");
		try (OutputStream out = Files.newOutputStream(tmp)) { p.store(out, "Project Raccoon skin"); }
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	public Path file() { return file; }
}
