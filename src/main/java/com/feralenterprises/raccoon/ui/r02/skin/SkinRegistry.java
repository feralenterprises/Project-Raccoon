package com.feralenterprises.raccoon.ui.r02.skin;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The skins this plugin can show: Classic Burrow (the approved R02 look, always first and the default), the other
 * built-in skins, and community skins found in one folder. A community skin that fails validation is listed in
 * {@link #refused()} with the reason and never shown; one whose parent is missing falls back to Classic Burrow.
 */
public final class SkinRegistry {
	/** Built-in skins beyond Classic Burrow, shipped in the plugin's resources. */
	public static final List<String> BUILT_IN = Collections.singletonList("ashen-burrow");
	public static final String RESOURCE_ROOT = "/raccoon/r02/skins/";

	private final Map<String, SkinPack> skins = new LinkedHashMap<>();
	private final Map<String, String> refused = new LinkedHashMap<>();

	private SkinRegistry() { skins.put(SkinPack.CLASSIC, SkinPack.CLASSIC_BURROW); }

	/** Classic Burrow plus the built-in skins (from {@code anchor}'s class loader) and the community folder, if any. */
	public static SkinRegistry load(Class<?> anchor, Path communityDir) {
		SkinRegistry r = new SkinRegistry();
		for (String id : BUILT_IN) {
			try { r.add(SkinLoader.classpath(anchor, RESOURCE_ROOT + id), true); }
			catch (IOException | RuntimeException e) { r.refused.put("built-in " + id, String.valueOf(e.getMessage())); }
		}
		if (communityDir != null && Files.isDirectory(communityDir)) {
			List<Path> entries = new ArrayList<>();
			try (DirectoryStream<Path> d = Files.newDirectoryStream(communityDir)) { for (Path p : d) entries.add(p); }
			catch (IOException e) { r.refused.put(communityDir.getFileName().toString(), "folder unreadable: " + e.getMessage()); }
			Collections.sort(entries);
			for (Path p : entries) {
				String n = p.getFileName().toString();
				if (!Files.isDirectory(p) && !n.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) continue;
				try { r.add(SkinLoader.community(p), false); }
				catch (IOException | RuntimeException e) { r.refused.put(n, String.valueOf(e.getMessage())); }
			}
		}
		return r;
	}

	private void add(SkinPack p, boolean builtIn) throws IOException {
		if (skins.containsKey(p.id)) throw new IOException("skin id '" + p.id + "' is already used" + (builtIn ? "" : " (built-in ids are reserved)"));
		skins.put(p.id, p);
	}

	public List<SkinPack> skins() { return Collections.unmodifiableList(new ArrayList<>(skins.values())); }
	public Map<String, String> refused() { return Collections.unmodifiableMap(refused); }
	public SkinPack get(String id) { return skins.get(id); }

	/** The skin with {@code id}, or Classic Burrow when it is unknown (a removed community skin, say). */
	public SkinPack getOrClassic(String id) { SkinPack p = id == null ? null : skins.get(id); return p == null ? SkinPack.CLASSIC_BURROW : p; }

	/** {@code p} followed by its ancestors; a missing or cyclic parent ends the chain (Classic Burrow follows). */
	public List<SkinPack> chain(SkinPack p) {
		List<SkinPack> c = new ArrayList<>();
		for (SkinPack s = p; s != null && !c.contains(s); s = s.parent == null ? null : skins.get(s.parent)) {
			c.add(s);
			if (c.size() > 8) break;
		}
		return c;
	}

	/** Activates {@code id} (or Classic Burrow) in the runtime. */
	public SkinPack activate(String id) {
		SkinPack p = getOrClassic(id);
		SkinRuntime.activate(chain(p));
		return p;
	}
}
