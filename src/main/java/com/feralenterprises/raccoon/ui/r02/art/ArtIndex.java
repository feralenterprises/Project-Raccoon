package com.feralenterprises.raccoon.ui.r02.art;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Name-keyed index of bundled R02 art: relative path, intrinsic size, SHA-256 of the shipped bytes and category.
 * Generated from the handoff manifest (bundled entries only) by {@code ArtIndexTool}; OSRS items and sprites are never
 * indexed here (retrieved natively by exact id).
 */
public final class ArtIndex {
	public static final class Entry {
		public final String name, path, sha256, category;
		public final int width, height;

		Entry(String name, String path, String sha256, String category, int width, int height) {
			this.name = name; this.path = path; this.sha256 = sha256; this.category = category; this.width = width; this.height = height;
		}

		public long decodedBytes() { return 4L * width * height; }
	}

	private final Map<String, Entry> entries;

	private ArtIndex(Map<String, Entry> entries) { this.entries = Collections.unmodifiableMap(entries); }

	/** Parses {@code {"schema":"raccoon-art-index/1","entries":[{name,path,sha256,category,w,h}...]}}. */
	public static ArtIndex parse(String json) {
		Map<String, Object> root = R02Json.obj(R02Json.parse(json));
		if (!"raccoon-art-index/1".equals(root.get("schema"))) throw new IllegalArgumentException("unexpected art index schema " + root.get("schema"));
		Map<String, Entry> m = new LinkedHashMap<>();
		for (Object o : R02Json.arr(root.get("entries"))) {
			Map<String, Object> e = R02Json.obj(o);
			String name = R02Json.str(e, "name");
			if (m.put(name, new Entry(name, R02Json.str(e, "path"), R02Json.str(e, "sha256"), R02Json.str(e, "category"),
				((Number) e.get("w")).intValue(), ((Number) e.get("h")).intValue())) != null) throw new IllegalArgumentException("duplicate art name " + name);
		}
		return new ArtIndex(m);
	}

	public Optional<Entry> entry(String name) { return Optional.ofNullable(entries.get(name)); }
	public Map<String, Entry> entries() { return entries; }
	public int size() { return entries.size(); }
}
