package gg.feral.burrow.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

final class PrePotItemNames {
	private static final Map<String, Integer> IDS = load();

	private PrePotItemNames() { }

	static Map<String, Integer> ids() { return IDS; }

	private static Map<String, Integer> load() {
		Map<String, Integer> ids = new LinkedHashMap<>();
		try (var input = PrePotItemNames.class.getResourceAsStream("pre-pot-item-names.tsv")) {
			if (input == null) throw new IOException("missing pre-pot item catalog");
			try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
				for (String line; (line = reader.readLine()) != null; ) {
					if (line.isBlank() || line.startsWith("#")) continue;
					String[] pair = line.split("\t", 2);
					if (ids.put(pair[0], Integer.parseInt(pair[1])) != null) throw new IOException("duplicate pre-pot item");
				}
			}
		} catch (IOException | RuntimeException e) {
			throw new ExceptionInInitializerError(e);
		}
		return Collections.unmodifiableMap(ids);
	}
}
