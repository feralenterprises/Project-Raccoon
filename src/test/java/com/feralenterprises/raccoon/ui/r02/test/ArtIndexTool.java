package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * Generates the art index ({@code raccoon-art-index/1}) from the handoff's {@code manifest/asset-manifest.json}: one entry
 * per bundled asset (OSRS items and sprites are native and never indexed). {@code --masters} indexes the master bytes
 * (recommended for byte-identity contracts such as the Tormented Demon portrait); default indexes the optimised runtime set.
 *
 * <p>Usage: {@code ArtIndexTool <handoff-dir> <out.json> [--masters]}
 */
public final class ArtIndexTool {
	public static void main(String[] a) throws IOException {
		Path h = Paths.get(a[0]);
		boolean masters = a.length > 2 && a[2].equals("--masters");
		Files.write(Paths.get(a[1]), generate(h, masters).getBytes(StandardCharsets.UTF_8));
	}

	public static String generate(Path handoff, boolean masters) throws IOException {
		Map<String, Object> man = R02Json.obj(R02Json.parse(new String(Files.readAllBytes(handoff.resolve("manifest/asset-manifest.json")), StandardCharsets.UTF_8)));
		StringBuilder b = new StringBuilder("{\"schema\":\"raccoon-art-index/1\",\"source\":\"").append(masters ? "masters" : "runtime").append("\",\"entries\":[\n");
		boolean first = true;
		List<Object> assets = R02Json.arr(man.get("assets"));
		for (Object o : assets) {
			Map<String, Object> e = R02Json.obj(o);
			if (!"bundle".equals(e.get("runtime_strategy"))) continue;
			String[] d = R02Json.str(e, "dims").split("x");
			b.append(first ? "" : ",\n").append("{\"name\":").append(q(R02Json.str(e, "name")))
				.append(",\"path\":").append(q(R02Json.str(e, masters ? "master_path" : "runtime_path")))
				.append(",\"sha256\":").append(q(R02Json.str(e, masters ? "master_sha256" : "runtime_sha256")))
				.append(",\"category\":").append(q(R02Json.str(e, "category")))
				.append(",\"w\":").append(d[0]).append(",\"h\":").append(d[1]).append('}');
			first = false;
		}
		return b.append("\n]}\n").toString();
	}

	private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
}
