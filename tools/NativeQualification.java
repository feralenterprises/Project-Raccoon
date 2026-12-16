import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * TPT-WINDOWS-FINAL-001 native qualification gate, run from the repository root after
 * {@code gradle -I test/qualification.gradle clean qualificationClasspath} on Gradle 8.10:
 *
 * <pre>java tools/NativeQualification.java [--accounts DIR [--account live-xxxxxxxxxxxx]] [--death-captures DIR]</pre>
 *
 * Needs only the pinned Temurin 11.0.33+10 (no Python). It refuses any classpath that is not the genuine RuneLite
 * 1.13.10 set: all 35 entries of playtest/runelite-1.13.10.lock must be present with their exact SHA-256, on the Gradle
 * compile classpath or, for JARs that only the client needs at run time, in the folder PLAY-RACCOON.cmd --check fills
 * (run that first). Nothing else but the pinned Lombok may be on the compile classpath. It then applies the test/qualify.py gates (one plugin
 * JAR under 10 MiB, Java 11 classes only), compiles and runs every regression program and tallies QUAL-060. With
 * --accounts (the RuneLite plugin-data accounts folder) it also runs the saved-record live plan replay
 * (tools/LivePlanReplay.java, on a temporary copy) and the held-out plus exact death-capture replay (outcomes and grave
 * fees) from DIR/death-captures/&lt;opaque folder&gt;, or from --death-captures, and the saved-record persistence and
 * isolation replay (tools/SavedRecordPersistence.java). It prints counts and verdicts only:
 * encounter names, capture numbers and statuses, never account names, item lists or file contents.
 */
public final class NativeQualification {
	static final String JDK = "Temurin-11.0.33+10";
	static final String LOMBOK = "lombok-1.18.30.jar";
	static final String LOMBOK_SHA256 = "14151b47582d570b4de16a147ece3bdbd19ace4aee5bde3a5578c87db9ecb998";
	static final long PACKAGE_LIMIT = 10L * 1024 * 1024;
	static int failures;

	public static void main(String[] args) throws Exception {
		Path deathCaptures = null, accounts = null;
		String account = null;
		for (int i = 0; i < args.length; i++) {
			if ("--death-captures".equals(args[i]) && i + 1 < args.length) deathCaptures = Paths.get(args[++i]);
			else if ("--accounts".equals(args[i]) && i + 1 < args.length) accounts = Paths.get(args[++i]);
			else if ("--account".equals(args[i]) && i + 1 < args.length) account = args[++i];
			else throw new IllegalArgumentException("Usage: java tools/NativeQualification.java [--accounts DIR [--account live-xxxxxxxxxxxx]] [--death-captures DIR]");
		}
		Path root = Paths.get("").toAbsolutePath();
		if (!Files.isRegularFile(root.resolve("PLAY-RACCOON.cmd")) || !Files.isDirectory(root.resolve("test")))
			throw new IllegalStateException("Run this from the Trash Panda Tracker checkout root");

		// 1. Toolchain.
		String vendorVersion = System.getProperty("java.vendor.version", "");
		gate("JDK " + vendorVersion + " (" + System.getProperty("java.runtime.version") + ")", JDK.equals(vendorVersion)
			&& "11.0.33+10".equals(System.getProperty("java.runtime.version")));
		Path bin = Paths.get(System.getProperty("java.home"), "bin");
		String exe = System.getProperty("os.name").toLowerCase().contains("win") ? ".exe" : "";
		String javac = bin.resolve("javac" + exe).toString(), javaExe = bin.resolve("java" + exe).toString();

		// 2. Genuine, checksum-verified RuneLite 1.13.10 classpath (no compile-time stand-ins).
		Map<String, String> lock = new TreeMap<>();
		for (String line : Files.readAllLines(root.resolve("playtest/runelite-1.13.10.lock"), StandardCharsets.UTF_8)) {
			String[] p = line.trim().split(" ");
			if (p.length == 2) lock.put(p[0], p[1].toLowerCase());
		}
		Path build = root.resolve("build");
		String cp = new String(Files.readAllBytes(build.resolve("qualification.cp")), StandardCharsets.UTF_8).trim();
		if (cp.isEmpty()) throw new IllegalStateException("Empty qualification classpath: run the Gradle step first");
		List<String> deps = new ArrayList<>();
		Map<String, String> seen = new TreeMap<>();
		int unexpected = 0;
		for (String entry : cp.split(Pattern.quote(File.pathSeparator))) {
			if (entry.isEmpty()) continue;
			Path p = Paths.get(entry).toAbsolutePath().normalize();
			if (p.startsWith(build.toAbsolutePath().normalize())) continue; // loose classes stay off, as in qualify.py
			deps.add(entry);
			String name = p.getFileName().toString();
			String hash = Files.isRegularFile(p) ? sha256(p) : "(not a file)";
			if (lock.containsKey(name)) seen.put(name, hash);
			else if (!(LOMBOK.equals(name) && LOMBOK_SHA256.equals(hash))) {
				unexpected++;
				System.out.println("UNEXPECTED classpath entry " + name);
			}
		}
		int matched = 0, onCompilePath = seen.size();
		Path runtime = Paths.get(System.getProperty("user.home"), "RaccoonPlaytest", "q1-waystation", "runelite", "1.13.10");
		for (String name : lock.keySet()) {
			Path p = runtime.resolve(name);
			if (!seen.containsKey(name) && Files.isRegularFile(p)) seen.put(name, sha256(p));
		}
		for (Map.Entry<String, String> pin : lock.entrySet()) {
			String got = seen.get(pin.getKey());
			if (pin.getValue().equals(got)) matched++;
			else System.out.println("PIN MISMATCH " + pin.getKey() + (got == null ? " missing" : " sha256 " + got));
		}
		gate("RuneLite 1.13.10 dependencies " + matched + "/" + lock.size() + " SHA-256 verified (" + onCompilePath + " compile, " + (seen.size() - onCompilePath) + " runtime only), " + unexpected + " unexpected",
			matched == lock.size() && lock.size() == 35 && unexpected == 0);

		// 3. Package gates (test/qualify.py).
		List<Path> jars;
		try (Stream<Path> s = Files.list(build.resolve("libs"))) {
			jars = s.filter(p -> p.toString().endsWith(".jar")).collect(Collectors.toList());
		}
		if (jars.size() != 1) throw new IllegalStateException("Expected one plugin JAR in build/libs, found " + jars.size());
		Path jar = jars.get(0);
		long size = Files.size(jar);
		int wrongVersion = 0, classes = 0;
		try (ZipFile z = new ZipFile(jar.toFile())) {
			for (ZipEntry e : java.util.Collections.list(z.entries())) {
				byte[] b;
				try (InputStream in = z.getInputStream(e)) { b = in.readAllBytes(); }
				if (e.getName().endsWith(".class")) {
					classes++;
					if (b.length < 8 || (((b[6] & 0xff) << 8) | (b[7] & 0xff)) != 55) wrongVersion++;
				}
			}
		}
		gate("plugin JAR " + size + " B (limit " + PACKAGE_LIMIT + " B), sha256 " + sha256(jar), size < PACKAGE_LIMIT);
		gate(classes + " classes target Java 11", classes > 0 && wrongVersion == 0);

		// 4. Every regression program, as test/qualify.py runs them.
		Path out = build.resolve("qualification");
		Files.createDirectories(out);
		List<Path> sources;
		try (Stream<Path> s = Files.walk(root.resolve("test"))) {
			sources = s.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList());
		}
		List<String> cpParts = new ArrayList<>();
		cpParts.add(out.toString());
		cpParts.add(jar.toString());
		cpParts.addAll(deps);
		String classpath = String.join(File.pathSeparator, cpParts);
		List<String> compile = new ArrayList<>(List.of(javac, "--release", "11", "-encoding", "UTF-8", "-cp", classpath, "-d", out.toString()));
		for (Path p : sources) compile.add(p.toString());
		if (run(compile, 600, null) != 0) throw new IllegalStateException("Regression programs did not compile");
		Pattern pkg = Pattern.compile("^package ([\\w.]+);", Pattern.MULTILINE);
		int programs = 0, passed = 0;
		Map<String, Integer> matrix = new LinkedHashMap<>();
		for (Path src : sources) {
			String code = new String(Files.readAllBytes(src), StandardCharsets.UTF_8);
			if (!code.contains("static void main")) continue;
			programs++;
			Matcher m = pkg.matcher(code);
			String stem = src.getFileName().toString().replaceFirst("\\.java$", "");
			String name = (m.find() ? m.group(1) + "." : "") + stem;
			List<String> lines = new ArrayList<>();
			int rc = run(List.of(javaExe, "-ea", "-Djava.awt.headless=true", "-cp", classpath, name), 120, lines);
			for (String l : lines) if (l.startsWith("MATRIX|")) {
				String[] f = l.split("\\|", 5);
				if (f.length >= 4) matrix.merge(f[3], 1, Integer::sum);
			}
			if (rc == 0) passed++;
			System.out.println((rc == 0 ? "PASS  " : "FAIL  ") + name);
		}
		gate(passed + "/" + programs + " regression programs passed", programs >= 41 && passed == programs);
		int cells = matrix.values().stream().mapToInt(Integer::intValue).sum();
		gate("QUAL-060 " + cells + " cells " + matrix, cells > 0 && !matrix.containsKey("FAIL"));

		// 5. Saved-record live plan replay (step 8), on a temporary copy of the owner's files.
		Path tools = build.resolve("native-tools");
		Files.createDirectories(tools);
		String tcp = tools + File.pathSeparator + classpath;
		if (accounts != null) {
			compileTool(javac, tcp, tools, root.resolve("tools/LivePlanReplay.java"));
			List<String> cmd = new ArrayList<>(List.of(javaExe, "-ea", "-Djava.awt.headless=true", "-cp", tcp,
				"com.feralenterprises.raccoon.playtest.r02.panel.outfit.LivePlanReplay", accounts.toAbsolutePath().toString()));
			if (account != null) cmd.add(account);
			gate("live-account plan replay (saved record): no plan needs more of an owned item than the account holds", run(cmd, 1800, null) == 0);
			compileTool(javac, tcp, tools, root.resolve("tools/SavedRecordPersistence.java"));
			List<String> persist = new ArrayList<>(List.of(javaExe, "-ea", "-Djava.awt.headless=true", "-cp", tcp,
				"com.feralenterprises.raccoon.playtest.r02.host.SavedRecordPersistence", accounts.toAbsolutePath().toString()));
			if (account != null) persist.add(account);
			gate("saved-record persistence and account isolation (temporary copy)", run(persist, 300, null) == 0);
			if (deathCaptures == null) {
				Path base = accounts.resolve("death-captures");
				List<Path> folders = new ArrayList<>();
				if (Files.isDirectory(base)) try (Stream<Path> s2 = Files.list(base)) {
					s2.filter(f -> Files.isDirectory(f) && f.getFileName().toString().matches("[0-9a-f]{16}")).forEach(folders::add);
				}
				if (folders.size() == 1) deathCaptures = folders.get(0);
				else System.out.println("BLOCKED  death captures: found " + folders.size()
					+ " opaque account folders under death-captures; pass --death-captures with the audited one");
			}
		} else System.out.println("SKIP  live-account plan replay (no --accounts folder given)");

		// 6. Native death-capture replay (held-out outcomes and grave fees).
		if (deathCaptures != null) {
			compileTool(javac, tcp, tools, root.resolve("tools/NativeDeathCaptureReplay.java"));
			int rc = run(List.of(javaExe, "-ea", "-Djava.awt.headless=true", "-cp", tcp, "gg.feral.burrow.deathkeep.NativeDeathCaptureReplay",
				deathCaptures.toAbsolutePath().toString()), 300, null);
			gate("native death-capture replay: no held-out contradiction, every kit answered exactly (outcomes, fees, risk)", rc == 0);
		} else System.out.println("SKIP  native death-capture replay (no death-captures folder)");

		System.out.println(failures == 0 ? "NATIVE QUALIFICATION: ALL AUTOMATED GATES PASSED" : "NATIVE QUALIFICATION: " + failures + " GATE(S) FAILED");
		System.exit(failures == 0 ? 0 : 1);
	}

	static void compileTool(String javac, String cp, Path out, Path source) throws Exception {
		if (run(List.of(javac, "--release", "11", "-encoding", "UTF-8", "-cp", cp, "-d", out.toString(), source.toString()), 300, null) != 0)
			throw new IllegalStateException("Could not compile " + source.getFileName());
	}

	static void gate(String what, boolean ok) {
		if (!ok) failures++;
		System.out.println((ok ? "PASS  " : "FAIL  ") + what);
	}

	/** Runs a child process, echoing its output; captured lines are also returned when {@code lines} is given. */
	static int run(List<String> command, int seconds, List<String> lines) throws IOException, InterruptedException {
		ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true);
		for (String v : List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH")) pb.environment().remove(v);
		Process p = pb.start();
		Thread pump = new Thread(() -> {
			try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				for (String l; (l = r.readLine()) != null; ) {
					System.out.println("      " + l);
					if (lines != null) synchronized (lines) { lines.add(l); }
				}
			} catch (IOException ignored) { }
		});
		pump.start();
		if (!p.waitFor(seconds, TimeUnit.SECONDS)) { p.destroyForcibly(); pump.join(); return -1; }
		pump.join();
		return p.exitValue();
	}

	static String sha256(Path p) throws Exception {
		MessageDigest d = MessageDigest.getInstance("SHA-256");
		try (InputStream in = Files.newInputStream(p)) {
			byte[] buf = new byte[1 << 16];
			for (int n; (n = in.read(buf)) > 0; ) d.update(buf, 0, n);
		}
		StringBuilder sb = new StringBuilder();
		for (byte b : d.digest()) sb.append(String.format("%02x", b));
		return sb.toString();
	}
}
