package com.feralenterprises.raccoon.playtest.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * R02 native playtest launcher (DEV ONLY). Starts the RuneLite 1.13.8 client in developer mode with the R02 playtest
 * host, and nothing else, in an isolated profile. Every launch first proves: the pinned JDK; a clean checkout whose
 * HEAD is on a GitHub remote of feralenterprises; the host JAR built from that HEAD; every classpath JAR matching the
 * lock by SHA-256; the RuneLite client really being 1.13.8; the frozen package being the accepted one; and a profile
 * that is ours and holds no saved sign-in. The child gets a sanitised environment (no Jagex launcher session
 * variables, no injected JVM options) and is torn down with its whole process tree when the launcher stops.
 *
 * <pre>
 * check       verify everything, change nothing, start nothing
 * launch      verify, then start the client (needs separate owner clearance)
 * record-lock write the lock from the resolved classpath (first time only; marked unreviewed)
 * wipe        delete the isolated profile (only a folder carrying the launcher's marker)
 * play-check  as check, for the PLAY launch
 * play        verify, then start the client in the PLAY profile: the owner signs in with the developer client's own
 *             Jagex Accounts panel (Jagex's sign-in window); the saved sign-in stays in the play profile between runs
 * play-wipe   delete the play profile, saved Raccoon sign-in included
 * </pre>
 *
 * <p>PLAY (owner repair, 27 Nov 2026) keeps every isolation rule of the review launch except three, each only for the
 * play profile: (1) it may hold the sign-in files RuneLite itself writes there (jagex-accounts.dat, the sign-in
 * helper's browser data); (2) the Jagex Launcher may stay open, so its own two AppData folders are not watched (the
 * RuneLite folders, ~/.runelite and ~/jagexcache still are); (3) the RuneLite SessionStore key in Windows Credential
 * Manager may appear (RuneLite creates it the first time it saves a sign-in, and never reads it out, overwrites or
 * deletes it; HostStubCheck pins that source). It never passes --insecure-write-credentials, never copies or reads
 * a credential, token or the owner's own ~/.runelite, and still strips Jagex Launcher session variables.
 */
public final class PlaytestLauncher {
	public static final String RUNELITE_VERSION = "1.13.8";
	public static final String JDK_VERSION = "11.0.33";
	public static final String JDK_VENDOR = "Eclipse Adoptium";
	/** Same digest as {@code r02.host.PackagePin.SUMS_SHA256} (a test asserts they agree). */
	public static final String PACKAGE_SUMS_SHA256 = "4266612cc8d66c71369397032d010f88fdb419bb0fe64fe87da75632265722c4";
	/** Same digest as {@code r02.host.LaneDiscovery.LANE_INPUTS_SHA256} (a test asserts they agree). */
	public static final String LANE_INPUTS_SHA256 = "1f6a821d37705b7c7acdca9d598c2c5e7f74f7462536c9bf0f9039086545cece";
	/** The private approved-art pack (owner repair, 27 Nov 2026): master bytes of every bundled image, art index, environment
	 * tokens and route backgrounds, built from the approved handoff outside the repository. Never committed. */
	public static final String ART_PACK_SHA256 = "f96f64dc1ea0430d2930f3d77cd61447d8e4efb6e4748e9686af6cdae10cb6b5";
	public static final String ART_PACK_NAME = "Project-Raccoon-R02-Art.zip";
	public static final String MAIN_CLASS = "com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestMain";
	public static final String MARKER = "RACCOON-R02-PLAYTEST-PROFILE";
	public static final String MARKER_CONTENT = "raccoon-r02-playtest-profile v1\n";
	/** The PLAY profile's marker: a different folder whose saved sign-in is kept; never usable by the review launch. */
	public static final String PLAY_MARKER_CONTENT = "raccoon-r02-play-profile v1\n";
	/** Jagex Launcher folders in APPDATA/LOCALAPPDATA: not watched in PLAY, where the Jagex Launcher may stay open. */
	static final List<String> JAGEX_LAUNCHER_APP_DIRS = Collections.unmodifiableList(Arrays.asList("Jagex", "Jagex Launcher"));
	static final String CREDENTIAL_ENTRY = "credential:RuneLite SessionStore";
	public static final Pattern GITHUB_REMOTE = Pattern.compile("^(https://github\\.com/|git@github\\.com:|ssh://git@github\\.com/)feralenterprises/[A-Za-z0-9._-]+?(\\.git)?/?$");
	/** Windows account name prefix of the dedicated standard test account (same rule as the FR-006 kit). */
	public static final String TEST_ACCOUNT_PREFIX = "RaccoonTest";
	/** BUILTIN\Administrators; listed by whoami /groups also as deny-only for a non-elevated administrator. */
	static final String ADMINISTRATORS_SID = "S-1-5-32-544";
	/** Mandatory integrity labels (locale-independent SIDs in whoami /groups): any label, and the elevated ones. */
	static final String INTEGRITY_LABEL_PREFIX = "S-1-16-";
	static final List<String> ELEVATED_LABELS = Collections.unmodifiableList(Arrays.asList("S-1-16-12288", "S-1-16-16384"));
	/** RuneLite and Jagex folders in APPDATA and LOCALAPPDATA watched recursively on an ordinary account. */
	static final List<String> RUNELITE_APP_DIRS = Collections.unmodifiableList(Arrays.asList("RuneLite", "Jagex", "Jagex Launcher"));
	/** Folders of the account's home watched recursively on an ordinary account (the owner's own RuneLite data). */
	static final List<String> RUNELITE_HOME_DIRS = Collections.unmodifiableList(Arrays.asList(".runelite", "jagexcache"));
	public static final String LATCH = "PLAYTEST-STOPPED.txt";
	/** Exit code of a launch whose post-run isolation check failed or could not be read, whatever the client returned. */
	public static final int EXIT_ISOLATION_FAILED = 3;
	public static final String ISOLATION_MAIN_FACTORY = "com.feralenterprises.raccoon.playtest.isolation.FilePreferencesFactory";
	/** Files that mean a real account session could be reused. Their presence blocks a launch. */
	public static final List<String> SIGN_IN_FILES = Collections.unmodifiableList(Arrays.asList(
		".runelite/credentials.properties", ".runelite/jagex-accounts.dat", ".runelite/session"));
	/** Child environment variables removed (names only are reported). */
	static final List<String> STRIPPED_EXACT = Collections.unmodifiableList(Arrays.asList(
		"JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH", "JAVA_OPTIONS"));
	static final String STRIPPED_PREFIX = "JX_";
	/** Fixed client arguments. Never --insecure-write-credentials, --sessionfile, --profile, --jav_config. */
	public static final List<String> CLIENT_ARGS = Collections.unmodifiableList(Arrays.asList("--developer-mode", "--disable-telemetry"));

	/**
	 * JVM options of RuneLite's official Windows launch (runelite/launcher native/config.json and bootstrap.json
	 * clientJvm17Arguments, checked 28 Nov 2026), less -Xmx768m: the R02 host adds the panel and approved art, so the
	 * heap stays the JVM default. -XX:ErrorFile is added per run (the crash report goes into the run record folder).
	 */
	public static final List<String> OFFICIAL_JVM_OPTIONS = Collections.unmodifiableList(Arrays.asList("-Xss2m", "-XX:CompileThreshold=1500"));
	/** The official launcher's AUTO hardware acceleration on Windows (HardwareAccelerationMode.DIRECTDRAW). */
	public static final List<String> OFFICIAL_WINDOWS_JAVA2D = Collections.unmodifiableList(Arrays.asList("-Dsun.java2d.d3d=true", "-Dsun.java2d.opengl=false"));
	/**
	 * LWJGL 3.3.2's Windows DllMain dereferences its JavaVM pointer on every thread exit (lwjgl.dll+0x10c5); the pointer
	 * is set only by JNI_OnLoad. A thread that ends while lwjgl.dll is mapped but before JNI_OnLoad has run crashes
	 * the process with 0xC0000005 and no JVM report. The host loads LWJGL on the main thread before any other thread
	 * starts (NativePreload); this option keeps the JVM's own compiler threads from ending meanwhile.
	 */
	public static final String STABLE_COMPILER_THREADS = "-XX:-UseDynamicNumberOfCompilerThreads";
	/** The DLLs RuneLite's official launcher refuses to load into the client (bootstrap.json runelite.launcher.blacklistedDlls). */
	public static final List<String> OFFICIAL_BLOCKED_DLLS = Collections.unmodifiableList(Arrays.asList("RTSSHooks.dll", "RTSSHooks64.dll",
		"NahimicOSD.dll", "NahimicMSIOSD.dll", "Nahimic2OSD.dll", "Nahimic2DevProps.dll", "k_fps32.dll", "k_fps64.dll", "SS2DevProps.dll", "SS2OSD.dll",
		"GTIII-OSD64-GL.dll", "GTIII-OSD64-VK.dll", "GTIII-OSD64.dll", "OWExplorer.dll", "OWClient.dll", "OWUtils.dll"));
	/** The host's console line for the LWJGL preload (NativePreload.LINE_PREFIX). */
	public static final String PRELOAD_LINE = "[raccoon-r02] LWJGL natives";
	public static final String CRASH_REPORT_PATTERN = "jvm_crash_pid_%p.log";

	/** Everything a test may vary. Production values come from {@link #production}. */
	public static final class Settings {
		Path repo;
		Path classpathFile;
		Path lockFile;
		Path profile;
		Path realHome;
		Path packageDir;
		Path laneInputs;
		/** The private approved-art pack ZIP (null: prototype painting, refused by check). */
		Path art;
		String scale = "java";
		/** NATIVE-AUDIT-001 F-03 diagnostic only: "default" (the client as shipped) or "disabled" (AWT mixing off). */
		String awtMixing = "default";
		/** PLAY launch in the owner's own RuneLite folder; false is the isolated no-login review. */
		boolean play;
		/**
		 * The official RuneLite client version, or null when unknown. The launcher reaches no network: the owner wrapper
		 * reads RuneLite's bootstrap and passes it as --official-client. Tests replace it.
		 */
		java.util.function.Supplier<String> officialClientVersion = () -> null;
		Map<String, String> environment;
		Pattern allowedRemote = GITHUB_REMOTE;
		String git = "git";
		Path javaHome = Paths.get(System.getProperty("java.home"));
		PrintStream out = System.out;
		/** The preferences-isolation JAR and its expected SHA-256 (production: from this launcher JAR's manifest). */
		Path isolationJar;
		String isolationSha;
		boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
		/** Runs an operating-system command and returns its output, or null when it fails (tests replace it). */
		java.util.function.Function<List<String>, String> command = PlaytestLauncher::run;
		/** Names of running processes (tests replace it). */
		java.util.function.Supplier<List<String>> processes = PlaytestLauncher::processNames;
		/**
		 * The OS account: name, whether it is an administrator, and whether this process is elevated (null = could not
		 * be read). Tests replace it; a two-value answer counts administrator membership as elevation.
		 */
		java.util.function.Supplier<String[]> account;
		/** SHA-256 the package's SHA256SUMS.txt must have (production: the accepted package; tests: a synthetic one). */
		String packageSumsSha256 = PACKAGE_SUMS_SHA256;
		/** The JDK the launcher must itself run on (production: Temurin 11.0.33; tests on another JDK name the running one). */
		String jdkVersion = JDK_VERSION, jdkVendor = JDK_VENDOR;
		/** Called with a phase name at fixed points of launch and wipe (tests observe lock timing; production: no-op). */
		java.util.function.Consumer<String> phase = x -> { };

		public static Settings production(Path repo, Map<String, String> env) {
			Settings s = new Settings();
			s.repo = repo;
			s.classpathFile = repo.resolve("playtest/host-plugin/build/playtest/classpath.txt");
			s.lockFile = repo.resolve("playtest/runelite-" + RUNELITE_VERSION + ".lock");
			s.realHome = Paths.get(System.getProperty("user.home"));
			s.profile = s.realHome.resolve(".raccoon-r02-playtest").resolve("profile");
			s.environment = env;
			s.isolationJar = repo.resolve("build/libs/raccoon-r02-isolation.jar");
			s.isolationSha = ownManifest("Isolation-SHA-256");
			s.account = () -> accountFacts(s);
			return s;
		}
	}

	/** One resolved classpath entry. */
	static final class Entry {
		final String sha256, coordinate;
		final Path path;
		Entry(String sha256, String coordinate, Path path) { this.sha256 = sha256; this.coordinate = coordinate; this.path = path; }
	}

	private final Settings s;
	private final List<String> report = new ArrayList<>();
	private boolean failed;
	private String commit, lockDigest, hostSha, lockReviewed;
	private Entry host;
	private final List<Entry> jars = new ArrayList<>();
	private volatile Process child;
	private FileChannel lockChannel;
	private FileLock instanceLock;

	public PlaytestLauncher(Settings settings) { this.s = Objects.requireNonNull(settings); }

	public static void main(String[] argv) throws Exception {
		List<String> args = new ArrayList<>(Arrays.asList(argv));
		if (args.isEmpty() || args.contains("--help")) { usage(); System.exit(args.isEmpty() ? 2 : 0); }
		String cmd = args.remove(0);
		Path repo = Paths.get(take(args, "--repo", ".")).toAbsolutePath().normalize();
		Settings st = Settings.production(repo, System.getenv());
		String pkg = take(args, "--package", null);
		if (pkg != null) st.packageDir = Paths.get(pkg).toAbsolutePath().normalize();
		String li = take(args, "--lane-inputs", null);
		if (li != null) st.laneInputs = Paths.get(li).toAbsolutePath().normalize();
		String oc = take(args, "--official-client", null);
		if (oc != null && oc.matches("[0-9]+(\\.[0-9]+){1,3}")) st.officialClientVersion = () -> oc;
		String ap = take(args, "--art", null);
		if (ap != null) st.art = Paths.get(ap).toAbsolutePath().normalize();
		String prof = take(args, "--profile", null);
		st.play = cmd.startsWith("play");
		if (st.play) st.profile = playProfile(st.realHome);
		if (prof != null) st.profile = Paths.get(prof).toAbsolutePath().normalize();
		st.scale = take(args, "--scale", "java");
		st.awtMixing = take(args, "--awt-mixing", "default");
		// The package folder may also be given on its own (what the wrapper scripts pass through).
		if (st.packageDir == null && args.size() == 1 && !args.get(0).startsWith("--")) st.packageDir = Paths.get(args.remove(0)).toAbsolutePath().normalize();
		if (!args.isEmpty()) { System.err.println("Unknown arguments: " + args); usage(); System.exit(2); }
		PlaytestLauncher l = new PlaytestLauncher(st);
		int rc;
		switch (cmd) {
			case "check": rc = l.check(true) ? 0 : 1; break;
			case "launch": rc = l.launch(); break;
			case "record-lock": rc = l.recordLock() ? 0 : 1; break;
			case "wipe": rc = l.wipe() ? 0 : 1; break;
			case "play-check": rc = l.check(true) ? 0 : 1; break;
			case "play": rc = l.launch(); break;
			case "play-wipe": rc = l.wipe() ? 0 : 1; break;
			default: usage(); rc = 2;
		}
		System.exit(rc);
	}

	/** The PLAY profile, beside (never inside) the review profile. */
	public static Path playProfile(Path realHome) { return realHome.resolve(".raccoon-r02-playtest").resolve("play-profile"); }

	/** The marker content this launch writes and accepts. */
	String marker() { return s.play ? PLAY_MARKER_CONTENT : MARKER_CONTENT; }

	private static void usage() {
		System.err.println("usage: PlaytestLauncher check|launch|record-lock|wipe|play-check|play|play-wipe [--repo DIR] [--package DIR] [--lane-inputs ZIP] [--art ZIP] [--profile DIR]"
			+ " [--scale java|launcher-default|<factor>] [--awt-mixing default|disabled]");
	}

	private static String take(List<String> args, String name, String def) {
		int i = args.indexOf(name);
		if (i < 0) return def;
		if (i + 1 >= args.size()) throw new IllegalArgumentException(name + " needs a value");
		String v = args.get(i + 1);
		args.remove(i + 1);
		args.remove(i);
		return v;
	}

	public List<String> report() { return Collections.unmodifiableList(report); }
	public boolean failed() { return failed; }

	// ---------------------------------------------------------------- verification

	/** Runs every check. With {@code packageRequired}, a missing --package fails. Changes nothing on disk. */
	public boolean check(boolean packageRequired) {
		report.clear();
		failed = false;
		jars.clear();
		host = null;
		if (!s.play) checkLatch();
		checkJdk();
		checkAccount();
		if (s.play) info("PLAY: RuneLite runs in your own RuneLite folder (" + home(ownRuneLite()) + ") with your own settings, Plugin Hub plugins and saved"
			+ " sign-in, the way Burrow's developer client does. RuneLite reads its own files; Raccoon never reads, copies or changes a credential."
			+ " The Jagex Launcher may stay open.");
		if (ordinaryAccount() && !s.play) info("ordinary account: the client still runs only in the playtest profile. Watched outside it: ~/.runelite and"
			+ " ~/jagexcache (recursively), new or removed top-level entries in your home" + (s.windows ? ", APPDATA and LOCALAPPDATA, their RuneLite"
			+ ", Jagex and Jagex Launcher folders (recursively), the shared Java preferences and the RuneLite SessionStore credential (never read)" : " and the shared Java preferences")
			+ ". Other activity elsewhere in your home is not watched");
		checkProcesses();
		checkRepo();
		checkClasspath();
		checkIsolationJar();
		checkPackage(packageRequired);
		checkLaneInputs();
		checkArt();
		if (s.play) {
			checkOwnRuneLite();
			checkPluginHubVersion();
		} else {
			checkProfile();
			checkProtectedLocations();
		}
		checkScale();
		checkAwtMixing();
		for (String r : report) s.out.println(r);
		s.out.println(failed ? "RESULT: REFUSED (nothing was started)" : "RESULT: READY");
		return !failed;
	}

	private void pass(String what) { report.add("PASS  " + what); }
	private void fail(String what) { report.add("FAIL  " + what); failed = true; }
	private void info(String what) { report.add("INFO  " + what); }

	private void checkJdk() {
		String v = System.getProperty("java.version"), vendor = System.getProperty("java.vendor");
		if (s.jdkVersion.equals(v) && s.jdkVendor.equals(vendor)) pass("JDK " + vendor + " " + v);
		else fail("JDK is " + vendor + " " + v + "; the playtest needs " + s.jdkVendor + " " + s.jdkVersion);
		if (!Files.isExecutable(javaExe())) fail("no java executable at " + home(javaExe()));
	}

	private void checkRepo() {
		try {
			// git searches parent folders: make sure the repository is this checkout, not one that happens to contain it.
			Path top = Paths.get(git("rev-parse", "--show-toplevel").trim()).toRealPath();
			if (!top.equals(s.repo.toRealPath())) { fail("git unavailable or not a repository: " + home(s.repo) + " is not a checkout root"); return; }
			String status = git("status", "--porcelain");
			if (!status.isEmpty()) fail("checkout has uncommitted or untracked changes; commit or remove them first");
			else pass("checkout clean");
			commit = git("rev-parse", "HEAD").trim();
			String remotes = git("branch", "-r", "--contains", "HEAD");
			List<String> onGithub = new ArrayList<>();
			for (String line : remotes.split("\n")) {
				String ref = line.trim();
				if (ref.isEmpty() || ref.contains(" -> ")) continue;
				String remote = ref.substring(0, ref.indexOf('/') < 0 ? ref.length() : ref.indexOf('/'));
				String url = git("config", "--get", "remote." + remote + ".url").trim();
				if (s.allowedRemote.matcher(url).matches()) onGithub.add(ref);
			}
			if (onGithub.isEmpty()) fail("HEAD " + shortSha(commit) + " is not on a fetched feralenterprises GitHub remote branch (push it, then git fetch)");
			else pass("HEAD " + shortSha(commit) + " is on " + String.join(", ", onGithub));
		} catch (IOException e) {
			fail("git unavailable or not a repository: " + e.getMessage());
		}
	}

	private void checkClasspath() {
		Path cp = s.classpathFile;
		if (!Files.isRegularFile(cp)) { fail("no resolved classpath (" + home(cp) + "); run the prepare step"); return; }
		String builtFrom = null;
		try {
			List<String> lines = Files.readAllLines(cp, StandardCharsets.UTF_8);
			for (String line : lines) if (line.startsWith("# commit ")) builtFrom = line.substring(9).trim();
			String problem = parseClasspath(lines);
			if (problem != null) { fail(problem); return; }
		} catch (IOException e) {
			fail("classpath unreadable: " + e.getMessage());
			return;
		}
		if (host == null) { fail("classpath has no host JAR"); return; }
		if (commit != null && !commit.equals(builtFrom)) fail("host JAR was built from " + shortSha(builtFrom) + ", not HEAD " + shortSha(commit) + "; run the prepare step again");
		else if (commit != null) pass("host JAR built from HEAD");
		hostSha = verifyFile(host, "host JAR");
		Map<String, String> lock = readLock();
		if (lock == null) return;
		boolean ok = true;
		Map<String, String> resolved = new TreeMap<>();
		for (Entry e : jars) resolved.put(e.coordinate, e.sha256);
		if (!resolved.keySet().equals(lock.keySet())) {
			List<String> extra = new ArrayList<>(resolved.keySet()); extra.removeAll(lock.keySet());
			List<String> missing = new ArrayList<>(lock.keySet()); missing.removeAll(resolved.keySet());
			fail("classpath differs from the lock: extra " + extra + ", missing " + missing);
			ok = false;
		}
		for (Entry e : jars) {
			String locked = lock.get(e.coordinate);
			if (locked != null && !locked.equals(e.sha256)) { fail(e.coordinate + " resolved with a different hash than the lock"); ok = false; }
			String actual = verifyFile(e, e.coordinate);
			if (actual == null) ok = false;
		}
		if (ok) pass(jars.size() + " RuneLite classpath JARs match the lock (SHA-256 recomputed now)");
		checkClientVersion();
	}

	/**
	 * Parses the resolved classpath into {@link #host} and {@link #jars}. Returns why it must be refused, or null. Every
	 * coordinate, every JAR file and the host appear once: a duplicate is never folded into one entry, because two
	 * entries for one coordinate (or one file under two names) would put a JAR on the client's classpath that the
	 * one-entry-per-coordinate lock comparison cannot account for.
	 */
	private String parseClasspath(List<String> lines) {
		java.util.Set<String> coordinates = new java.util.HashSet<>();
		java.util.Set<Path> files = new java.util.HashSet<>();
		for (String line : lines) {
			if (line.startsWith("#") || line.trim().isEmpty()) continue;
			String[] p = line.split(" ", 3);
			if (p.length != 3) return "malformed classpath line: " + line;
			Entry e = new Entry(p[0], p[1], Paths.get(p[2]));
			if (!coordinates.add(e.coordinate))
				return "resolved classpath lists " + ("host".equals(e.coordinate) ? "the host JAR" : e.coordinate) + " twice (duplicate); run the prepare step again";
			if (!files.add(realOf(e.path))) return "resolved classpath lists the file " + home(e.path) + " twice (duplicate); run the prepare step again";
			if ("host".equals(e.coordinate)) host = e; else jars.add(e);
		}
		return null;
	}

	/** Returns the recomputed hash, or null (and a FAIL) when the file is missing or differs. */
	private String verifyFile(Entry e, String label) {
		try {
			if (!Files.isRegularFile(e.path)) { fail(label + " missing: " + home(e.path)); return null; }
			String actual = sha256(e.path);
			if (!actual.equals(e.sha256)) { fail(label + " changed since it was resolved (" + home(e.path) + ")"); return null; }
			return actual;
		} catch (IOException x) {
			fail(label + " unreadable: " + x.getMessage());
			return null;
		}
	}

	private Map<String, String> readLock() {
		Path f = s.lockFile;
		if (!Files.isRegularFile(f)) { fail("no classpath lock (" + home(f) + "); run record-lock once, then have it independently compared"); return null; }
		Map<String, String> m = new TreeMap<>();
		try {
			byte[] bytes = Files.readAllBytes(f);
			lockDigest = sha256(bytes);
			String version = null;
			for (String line : new String(bytes, StandardCharsets.UTF_8).split("\n")) {
				line = line.trim();
				if (line.startsWith("# reviewed:")) lockReviewed = line.substring(11).trim();
				if (line.startsWith("runelite.version=")) version = line.substring(17);
				if (line.startsWith("#") || line.isEmpty() || line.startsWith("runelite.version=")) continue;
				String[] p = line.split(" ");
				if (p.length < 2 || !p[0].matches("[0-9a-f]{64}")) { fail("malformed lock line: " + line); return null; }
				if (m.put(p[1], p[0]) != null) { fail("duplicate lock entry " + p[1]); return null; }
			}
			if (!RUNELITE_VERSION.equals(version)) { fail("lock is for RuneLite " + version + ", not " + RUNELITE_VERSION); return null; }
		} catch (IOException e) {
			fail("lock unreadable: " + e.getMessage());
			return null;
		}
		if ("yes".equals(lockReviewed)) pass("lock " + shortSha(lockDigest) + " independently reviewed");
		else fail("lock " + shortSha(lockDigest) + " is not marked independently reviewed; a launch needs the reviewed lock committed by Feral");
		return m;
	}

	private void checkClientVersion() {
		Entry client = null;
		for (Entry e : jars) if (e.coordinate.equals("net.runelite:client:" + RUNELITE_VERSION)) client = e;
		if (client == null) { fail("classpath has no net.runelite:client:" + RUNELITE_VERSION); return; }
		try (ZipFile z = new ZipFile(client.path.toFile())) {
			ZipEntry p = z.getEntry("net/runelite/client/runelite.properties");
			Properties props = new Properties();
			if (p != null) try (InputStream in = z.getInputStream(p)) { props.load(in); }
			String v = props.getProperty("runelite.version");
			if (RUNELITE_VERSION.equals(v)) pass("client JAR reports runelite.version=" + v);
			else fail("client JAR reports runelite.version=" + v + ", expected " + RUNELITE_VERSION);
		} catch (IOException e) {
			fail("client JAR unreadable: " + e.getMessage());
		}
	}

	private void checkPackage(boolean required) {
		if (s.packageDir == null) { if (required) fail("no --package given (the extracted Project-Raccoon-R02 folder)"); return; }
		Path root = s.packageDir;
		if (!Files.isRegularFile(root.resolve("SHA256SUMS.txt")) && Files.isDirectory(root.resolve("Project-Raccoon-R02"))) root = root.resolve("Project-Raccoon-R02");
		root = root.toAbsolutePath().normalize();
		Path sums = root.resolve("SHA256SUMS.txt");
		try {
			if (!Files.isRegularFile(sums, java.nio.file.LinkOption.NOFOLLOW_LINKS)) { fail("not an extracted R02 package: " + home(s.packageDir)); return; }
			String d = sha256(sums);
			if (s.packageSumsSha256.equals(d)) { pass("frozen package is the accepted R02 package (" + shortSha(d) + ")"); s.packageDir = root; }
			else fail("frozen package is not the accepted R02 package (SHA256SUMS.txt " + shortSha(d) + ")");
			if (realOf(root).startsWith(realOf(s.repo))) fail("frozen package is inside the repository; keep it outside (it may hold personal data)");
			verifyPayloads(root, sums);
		} catch (IOException e) {
			fail("package unreadable: " + e.getMessage());
		}
	}

	/**
	 * Every file the package's SHA256SUMS.txt lists is present and has that hash now, and the package holds nothing else:
	 * no unlisted file, no link or junction, no entry outside the package. Pinning SHA256SUMS.txt alone would accept a
	 * package whose payloads were changed after the sums were written.
	 */
	private void verifyPayloads(Path root, Path sums) throws IOException {
		Map<String, String> listed = new TreeMap<>();
		for (String line : Files.readAllLines(sums, StandardCharsets.UTF_8)) {
			String t = line.trim();
			if (t.isEmpty()) continue;
			String[] p = t.split("\\s+", 2);
			if (p.length != 2 || !p[0].matches("[0-9a-fA-F]{64}")) { fail("malformed SHA256SUMS.txt line in the package"); return; }
			String rel = (p[1].startsWith("*") ? p[1].substring(1) : p[1]).replace('\\', '/');
			Path f = root.resolve(rel).normalize();
			boolean escapes = rel.startsWith("/") || rel.matches("^[A-Za-z]:.*") || Arrays.asList(rel.split("/")).contains("..") || !f.startsWith(root);
			if (escapes) { fail("SHA256SUMS.txt names a file outside the package (" + rel + ")"); return; }
			if (listed.put(rel, p[0].toLowerCase(java.util.Locale.ROOT)) != null) { fail("SHA256SUMS.txt lists " + rel + " twice"); return; }
		}
		if (listed.isEmpty()) { fail("SHA256SUMS.txt in the package lists no files"); return; }
		List<String> links = new ArrayList<>(), unlisted = new ArrayList<>(), missing = new ArrayList<>(), changed = new ArrayList<>();
		Walk w = walk(root, null, null);
		if (!w.unreadable.isEmpty()) { fail("package entries could not be read " + first(w.unreadable)); return; }
		for (Map.Entry<String, BasicFileAttributes> e : w.entries.entrySet()) {
			BasicFileAttributes a = e.getValue();
			if (a.isSymbolicLink() || a.isOther()) links.add(e.getKey());
			else if (a.isRegularFile() && !e.getKey().equals("SHA256SUMS.txt") && !listed.containsKey(e.getKey())) unlisted.add(e.getKey());
		}
		for (Map.Entry<String, String> e : listed.entrySet()) {
			Path f = root.resolve(e.getKey());
			BasicFileAttributes a = w.entries.get(e.getKey());
			if (a == null || !a.isRegularFile()) { missing.add(e.getKey()); continue; }
			if (!e.getValue().equals(sha256(f))) changed.add(e.getKey());
		}
		boolean ok = true;
		if (!links.isEmpty()) { fail("package contains a link or junction " + first(links)); ok = false; }
		if (!missing.isEmpty()) { fail(missing.size() + " package payload(s) missing " + first(missing)); ok = false; }
		if (!changed.isEmpty()) { fail("package content does not match SHA256SUMS.txt for " + changed.size() + " payload(s) " + first(changed)); ok = false; }
		if (!unlisted.isEmpty()) { fail(unlisted.size() + " package file(s) not listed in SHA256SUMS.txt " + first(unlisted)); ok = false; }
		if (ok) pass("all " + listed.size() + " package payloads match SHA256SUMS.txt (recomputed now; no unlisted files or links)");
	}

	private void warn(String what) { report.add("WARN  " + what); }

	private static String first(List<String> l) {
		return l.size() <= 5 ? l.toString() : l.subList(0, 5) + " and " + (l.size() - 5) + " more";
	}

	// ---------------------------------------------------------------- PLAY in the owner's own RuneLite folder (28 Nov 2026)

	/** The owner's own RuneLite folder: what PLAY runs in (RuneLite's RUNELITE_DIR for the real home). */
	Path ownRuneLite() { return s.realHome.toAbsolutePath().normalize().resolve(".runelite"); }

	/** Where PLAY keeps its run records and settings backups: Raccoon's own folder, never inside ~/.runelite. */
	Path playRoot() { return s.realHome.toAbsolutePath().normalize().resolve(".raccoon-r02-playtest"); }

	/** Sign-in sources RuneLite's developer client uses by itself, by presence only (never opened). */
	static final List<String[]> OWN_SIGN_IN = Collections.unmodifiableList(Arrays.asList(
		new String[] {"credentials.properties", "Jagex Launcher developer sign-in (RuneLite's documented --insecure-write-credentials file)"},
		new String[] {"jagex-accounts.dat", "RuneLite's own Jagex Accounts sign-in"}));

	private void checkOwnRuneLite() {
		Path rl = ownRuneLite();
		BasicFileAttributes ra = null;
		try { ra = Files.readAttributes(rl, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS); } catch (IOException ignored) { }
		if (ra != null && (ra.isSymbolicLink() || ra.isOther())) { fail("your RuneLite folder " + home(rl) + " is a link or junction; PLAY refuses to follow it"); return; }
		if (!Files.isDirectory(rl)) { info("no RuneLite folder yet (" + home(rl) + "): RuneLite creates it; there are no saved settings, plugins or sign-in to use"); return; }
		List<String> found = new ArrayList<>();
		for (String[] f : OWN_SIGN_IN) if (Files.isRegularFile(rl.resolve(f[0]))) found.add(f[0] + " = " + f[1]);
		if (found.isEmpty()) warn("no saved Jagex sign-in in " + home(rl) + " that a developer client can use (credentials.properties or jagex-accounts.dat);"
			+ " the same setup Burrow needs: see OWNER-INSTRUCTIONS.md, Signing in");
		else pass("saved sign-in RuneLite will use itself (not opened by Raccoon): " + String.join("; ", found));
		int plugins = 0;
		try (java.util.stream.Stream<Path> st = Files.list(rl.resolve("plugins"))) {
			plugins = (int) st.filter(f -> f.getFileName().toString().endsWith(".jar")).count();
		} catch (IOException ignored) {
			// no Plugin Hub cache yet
		}
		boolean settings = Files.isDirectory(rl.resolve("profiles2")) || Files.isRegularFile(rl.resolve("settings.properties"));
		pass("your RuneLite settings " + (settings ? "found" : "not found yet") + "; Plugin Hub plugin files cached: " + plugins
			+ " (RuneLite loads the ones you installed; settings are backed up before every PLAY start, sign-in files excluded)");
	}

	/** Plugin Hub serves plugins for the client's own version: warn when RuneLite has moved past the pinned client. */
	private void checkPluginHubVersion() {
		String latest = s.officialClientVersion == null ? null : s.officialClientVersion.get();
		if (latest == null) info("current official RuneLite version not known (offline?); Plugin Hub plugins load only when it is " + RUNELITE_VERSION);
		else if (latest.equals(RUNELITE_VERSION)) pass("RuneLite " + RUNELITE_VERSION + " is the current official release (Plugin Hub plugins match)");
		else warn("RuneLite " + latest + " is now the official release; this candidate runs " + RUNELITE_VERSION
			+ ", and Plugin Hub plugins built for " + latest + " may not load until Raccoon is updated");
	}

	/** Settings files copied before PLAY starts: RuneLite profiles and settings only, never a sign-in file. */
	static boolean backedUp(Path rel) {
		String n = rel.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
		if (n.contains("credential") || n.contains("jagex-accounts") || n.contains("session") || n.contains("token")) return false;
		String top = rel.getName(0).toString();
		return rel.getNameCount() == 1 ? n.equals("settings.properties") : top.equals("profiles2");
	}

	static final int BACKUPS_KEPT = 5;

	/** Copies the owner's RuneLite settings into Raccoon's folder (kept: the newest five). Returns the record line. */
	String backupSettings(String runId) {
		Path rl = ownRuneLite();
		if (!Files.isDirectory(rl)) return "INFO  settings backup: no RuneLite folder yet";
		Path root = playRoot().resolve("settings-backups"), dest = root.resolve(runId);
		List<Path> files = new ArrayList<>();
		long[] bytes = {0};
		try {
			for (Path start : new Path[] {rl.resolve("settings.properties"), rl.resolve("profiles2")}) {
				if (!Files.exists(start, java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
				Files.walkFileTree(start, new java.nio.file.SimpleFileVisitor<Path>() {
					@Override
					public java.nio.file.FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
						// A Windows junction reports as a directory: never descend into a link.
						return a.isSymbolicLink() || a.isOther() ? java.nio.file.FileVisitResult.SKIP_SUBTREE : java.nio.file.FileVisitResult.CONTINUE;
					}
					@Override
					public java.nio.file.FileVisitResult visitFile(Path f, BasicFileAttributes a) {
						if (a.isRegularFile() && backedUp(rl.relativize(f))) { files.add(f); bytes[0] += a.size(); }
						return java.nio.file.FileVisitResult.CONTINUE;
					}
				});
			}
			if (files.size() > 5000 || bytes[0] > 100L * 1024 * 1024) return "WARN  settings backup skipped: " + files.size() + " files, " + bytes[0] + " bytes (too large)";
			for (Path f : files) {
				Path to = dest.resolve(rl.relativize(f).toString());
				Files.createDirectories(to.getParent());
				Files.copy(f, to, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES, java.nio.file.LinkOption.NOFOLLOW_LINKS);
			}
			List<Path> old = new ArrayList<>();
			try (java.util.stream.Stream<Path> st = Files.list(root)) {
				st.filter(d -> d.getFileName().toString().matches("run-[0-9]{8}-[0-9]{6}(-[0-9]{1,6})?") && Files.isDirectory(d, java.nio.file.LinkOption.NOFOLLOW_LINKS)).sorted(java.util.Comparator.comparing((Path d) -> d.getFileName().toString().substring(0, 19))
					.thenComparingInt(d -> d.getFileName().toString().length() > 19 ? Integer.parseInt(d.getFileName().toString().substring(20)) : 1)).forEach(old::add);
			}
			for (int i = 0; i < old.size() - BACKUPS_KEPT; i++) deleteOwnTree(old.get(i));
			return "INFO  settings backup: " + files.size() + " file(s) (RuneLite profiles and settings, no sign-in file) in " + home(dest);
		} catch (IOException e) {
			return "WARN  settings backup failed (" + e.getMessage() + "); RuneLite starts anyway";
		}
	}

	/** Deletes a backup folder Raccoon made; links are removed themselves, never followed. */
	private static void deleteOwnTree(Path dir) throws IOException {
		Files.walkFileTree(dir, new java.nio.file.SimpleFileVisitor<Path>() {
			@Override
			public java.nio.file.FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
				if (a.isSymbolicLink() || a.isOther()) throw new IOException("refusing to delete through a link or junction: " + d);
				return java.nio.file.FileVisitResult.CONTINUE;
			}
			@Override
			public java.nio.file.FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return java.nio.file.FileVisitResult.CONTINUE; }
			@Override
			public java.nio.file.FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException { Files.delete(d); return java.nio.file.FileVisitResult.CONTINUE; }
		});
	}

	/** What the host saw in a PLAY run (its events.log): login and live account data, the gameplay result. */
	static List<String> gameplaySummary(Path hostEvents) {
		List<String> out = new ArrayList<>();
		List<String> ev;
		try {
			ev = Files.readAllLines(hostEvents, StandardCharsets.UTF_8);
		} catch (IOException e) {
			out.add("FAIL  gameplay: the Raccoon host left no record (it did not start)");
			return out;
		}
		boolean started = false, loggedIn = false, live = false;
		for (String l : ev) {
			String[] p = l.split(" ", 3);
			if (p.length < 2) continue;
			if (p[1].equals("session")) started = true;
			if (p[1].equals("logged-in")) loggedIn = true;
			if (p[1].equals("live")) live = true;
		}
		out.add(started ? "PASS  gameplay: the Raccoon panel started" : "FAIL  gameplay: the Raccoon panel did not start");
		out.add(loggedIn ? "PASS  gameplay: the client logged in to the game" : "FAIL  gameplay: the client never logged in to the game (startup alone is not gameplay)");
		out.add(live ? "PASS  gameplay: live account data reached Raccoon" : "FAIL  gameplay: no live account data reached Raccoon" + (loggedIn ? "" : " (needs a login)"));
		return out;
	}

	/** PLAY: verify, back up settings, start RuneLite in the owner's own RuneLite folder, wait, report gameplay. */
	int launchOwn() throws IOException, InterruptedException {
		if (!check(true)) return 1;
		if (!acquireLock()) return 1;
		try {
			String base = "run-" + ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")), runId = base;
			// Two starts in the same second never share a run record or a settings backup.
			for (int n = 2; Files.exists(runDir(runId), java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.exists(playRoot().resolve("settings-backups").resolve(runId)); n++) runId = base + "-" + n;
			Path runDir = runDir(runId);
			Files.createDirectories(runDir);
			List<String> rec = new ArrayList<>(report);
			rec.add("INFO  run " + runId + " (PLAY in your own RuneLite folder " + home(ownRuneLite()) + ")");
			rec.add(backupSettings(runId));
			List<String> removed = new ArrayList<>();
			ProcessBuilder pb = new ProcessBuilder(childCommand(runId));
			pb.environment().clear();
			pb.environment().putAll(childEnvironment(removed));
			pb.directory(s.realHome.toFile());
			pb.redirectErrorStream(true);
			pb.redirectOutput(runDir.resolve("client-console.log").toFile());
			rec.add("INFO  environment removed from the client: " + (removed.isEmpty() ? "none" : String.join(", ", removed)));
			rec.add("INFO  client arguments " + CLIENT_ARGS);
			writeRecord(runDir, rec, null);
			Thread hook = new Thread(this::terminate, "raccoon-r02-teardown");
			Runtime.getRuntime().addShutdownHook(hook);
			s.out.println("Starting RuneLite " + RUNELITE_VERSION + " with Raccoon in your own RuneLite folder (" + runId + "). Log in as usual, then open the"
				+ " Raccoon tab. Close the client window to finish.");
			int rc;
			ModuleWatch modules = null;
			long pid = -1;
			try {
				child = pb.start();
				pid = child.pid();
				if (s.windows) modules = new ModuleWatch(pid);
				rc = child.waitFor();
			} finally {
				if (modules != null) modules.stop();
				terminate();
				try { Runtime.getRuntime().removeShutdownHook(hook); } catch (IllegalStateException ignored) { }
			}
			s.phase.accept("launch:postflight");
			rec.add("INFO  client exit code " + rc);
			List<String> crash = crashDiagnostics(runDir, pid, rc, modules == null ? null : modules.last());
			rec.addAll(crash);
			List<String> game = gameplaySummary(runDir.resolve("host").resolve("events.log"));
			rec.addAll(game);
			writeRecord(runDir, rec, null);
			s.out.println("Finished (client exit " + rc + "). Run record: " + home(runDir));
			for (String g : game) s.out.println(g);
			if (nativeCrash(rc, s.windows) || hasCrashReport(crash)) {
				s.out.println("CRASH: the client stopped abnormally (" + describeExit(rc, s.windows) + "). Crash diagnostics are in " + home(runDir) + ":");
				for (String line : crash) if (!line.startsWith("INFO  host:")) s.out.println("  " + line);
				s.out.println("Send that folder to Solis. A JVM crash report (jvm_crash_pid_*.log), if present, lists your environment variables and"
					+ " folder paths; look it over first if you wish.");
			}
			return rc;
		} finally {
			releaseLock();
		}
	}

	private void checkProfile() {
		Path p = s.profile.toAbsolutePath().normalize();
		String problem = profileProblem();
		if (problem != null) { fail(problem); return; }
		if (Files.exists(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
			List<String> found = signInFiles(p);
			if (s.play) pass("play profile " + home(p) + (found.isEmpty() ? " (no saved sign-in yet: sign in once with the Jagex Accounts button)"
				: " (your saved Raccoon sign-in is kept here: " + found.size() + " file(s); play-wipe removes it)"));
			else if (!found.isEmpty()) fail("profile holds saved sign-in files " + found + "; run wipe before the next playtest");
			else pass("isolated profile " + home(p) + " (no saved sign-in, no links or junctions)");
		} else {
			pass("isolated profile " + home(p) + " (new)");
		}
	}

	/**
	 * Why the profile may not be used (launch) or deleted (wipe), or null. Judged on real paths, so neither a link to
	 * the home, the real .runelite or the repository, nor 8.3 short names, can pass for an isolated folder; then no
	 * existing component of the profile path (ancestors included) and not its instance lock may be a link, junction or
	 * other reparse point; then an existing profile must carry the marker and hold no nested link or junction.
	 */
	String profileProblem() {
		Path p = s.profile.toAbsolutePath().normalize();
		Path rp = realOf(p), rh = realOf(s.realHome), rr = realOf(s.repo);
		if (rp.equals(rh) || rp.startsWith(rh.resolve(".runelite")) || rp.startsWith(rr) || rh.startsWith(rp) || rr.startsWith(rp))
			return "profile " + home(p) + " is not an isolated folder (must not be your home, your real .runelite, the repository or a parent of them)";
		String linked = linkedComponent(p);
		if (linked != null) return "profile path goes through a link or junction (" + linked + "); use a plain folder";
		Path lock = lockPath();
		if (Files.exists(lock, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
			try {
				BasicFileAttributes a = Files.readAttributes(lock, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
				if (!a.isRegularFile() || a.isOther()) return "the playtest instance lock " + home(lock) + " is a link or junction, not a plain file";
			} catch (IOException e) {
				return "the playtest instance lock " + home(lock) + " could not be read";
			}
		}
		if (Files.exists(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
			if (!isOurs(p, marker())) return "profile folder exists but was not made by this launcher" + (s.play ? " for PLAY" : "") + ": " + home(p);
			List<String> unsafe = unsafeEntries(p);
			if (!unsafe.isEmpty()) return "the profile contains links, junctions or other redirections " + first(unsafe) + "; remove them by hand or ask Solis";
		}
		return null;
	}

	/** The first existing component of {@code p} (root excluded) that is a link, junction or other reparse point, or null. */
	String linkedComponent(Path p) {
		Path cur = p.getRoot();
		for (Path part : p) {
			cur = cur == null ? part : cur.resolve(part);
			if (!Files.exists(cur, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return null;
			try {
				BasicFileAttributes a = Files.readAttributes(cur, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
				if (a.isSymbolicLink() || a.isOther()) return home(cur);
			} catch (IOException e) {
				return home(cur) + " (unreadable)";
			}
		}
		return null;
	}

	/** The real location of {@code p}: its nearest existing ancestor resolved through links, plus the part not yet made. */
	static Path realOf(Path p) {
		Path a = p.toAbsolutePath().normalize();
		Path rest = null;
		while (a != null) {
			try {
				Path r = a.toRealPath();
				return rest == null ? r : r.resolve(rest).normalize();
			} catch (IOException e) {
				Path name = a.getFileName();
				if (name == null) break;
				rest = rest == null ? name : name.resolve(rest);
				a = a.getParent();
			}
		}
		return p.toAbsolutePath().normalize();
	}

	/** Fail closed: the protected locations must be readable now, in check as in launch. */
	/** The protected-location snapshot taken by the last check (compared with the launch's own on an ordinary account). */
	private Snapshot checked;

	private void checkProtectedLocations() {
		Snapshot sn = safeSnapshot();
		checked = sn;
		if (!sn.incomplete.isEmpty()) fail("protected locations could not be read " + first(sn.incomplete) + "; nothing can be started");
		else pass("protected locations outside the profile readable (" + sn.entries.size() + " entries)");
	}
	private void checkScale() {
		if (scaleProperties() == null) fail("--scale must be java, launcher-default or a factor such as 1.5");
		else info("scaling mode " + s.scale + " " + scaleProperties());
	}

	/**
	 * NATIVE-AUDIT-001 F-03: a one-run A/B of the EDT stall signature (Component.applyCurrentShape, AWT heavyweight and
	 * lightweight mixing). "disabled" is a diagnostic launch only, named in the run record; it is never a default and
	 * nothing is persisted, so the next start without the option is the client as shipped.
	 */
	private void checkAwtMixing() {
		List<String> p = awtMixingProperties();
		if (p == null) fail("--awt-mixing must be default or disabled");
		else if (p.isEmpty()) info("AWT mixing default");
		else warn("DIAGNOSTIC: AWT mixing disabled for this run only " + p + " (NATIVE-AUDIT-001 F-03 A/B; not a fix)");
	}

	/** JVM properties for the AWT mixing A/B, or null when invalid. */
	List<String> awtMixingProperties() {
		if ("default".equals(s.awtMixing)) return Collections.emptyList();
		if ("disabled".equals(s.awtMixing)) return Collections.singletonList("-Dsun.awt.disableMixing=true");
		return null;
	}

	/** JVM properties for the scaling mode (NATIVE-VERIFICATION-PLAN-R2 L-modes), or null when invalid. */
	List<String> scaleProperties() {
		if ("java".equals(s.scale)) return Collections.emptyList();
		if ("launcher-default".equals(s.scale)) return Collections.singletonList("-Dsun.java2d.dpiaware=false");
		if (s.scale.matches("[1-4](\\.[0-9]{1,2})?")) return Arrays.asList("-Dsun.java2d.dpiaware=true", "-Dsun.java2d.uiScale=" + s.scale);
		return null;
	}

	/** A run that changed a protected location latches the launcher until Solis has reviewed the run record. */
	Path latchFile() { return s.realHome.resolve(".raccoon-r02-playtest").resolve(LATCH); }

	private void checkLatch() {
		if (Files.exists(latchFile()))
			fail("a previous playtest changed a protected location (" + home(latchFile()) + "); send its run record to Solis. Only the reviewer removes this file");
	}

	/** Whether this is an ordinary (owner's regular) account rather than the dedicated RaccoonTest account. Fixed per launcher. */
	private Boolean ordinary;

	boolean ordinaryAccount() {
		if (ordinary == null) {
			String[] f = s.account == null ? null : s.account.get();
			// Unknown name: the stricter dedicated-account rules and full-home watch apply (and the check refuses anyway).
			ordinary = f != null && f[0] != null && !f[0].toLowerCase(java.util.Locale.ROOT).startsWith(TEST_ACCOUNT_PREFIX.toLowerCase(java.util.Locale.ROOT));
		}
		return ordinary;
	}

	/**
	 * Two account kinds. The dedicated standard test account (FR-006 kit rule): the name starts with RaccoonTest, it is
	 * not an administrator, it has no RuneLite folder of its own and (Windows) no installed RuneLite; its whole home and
	 * AppData are watched. An ordinary account (the owner's regular Windows account, issue #1 owner blocker): any name,
	 * an existing normal RuneLite and saved sign-in allowed, but the launcher must not run elevated. The owner's RuneLite
	 * data is never used: the client's home, temporary files, AppData and Java preferences point into the playtest profile,
	 * the profile must hold no sign-in files, and the owner's RuneLite/Jagex locations, the Java preferences and the
	 * SessionStore credential are watched before and after. RuneLite 1.13.8 touches Windows Credential Manager only to
	 * read or create the SessionStore key when saving or loading jagex-accounts.dat in its own folder (the profile); it
	 * never deletes it (HostStubCheck pins that source).
	 */
	private void checkAccount() {
		String[] f = s.account == null ? null : s.account.get();
		String elevated = f == null ? null : f.length > 2 ? f[2] : f.length > 1 ? f[1] : null;
		if (f == null || f[0] == null || f[1] == null || elevated == null) { fail("could not read the operating-system account; nothing is started"); return; }
		if (ordinaryAccount()) {
			if ("yes".equals(elevated)) {
				fail("running elevated (Run as administrator); start START-R02.cmd with a normal double-click instead");
				return;
			}
			pass("ordinary account " + f[0] + " (not elevated); your own RuneLite folder, saved sign-in and Credential Manager entries are not used, changed or removed");
			return;
		}
		boolean ok = true;
		if ("yes".equals(f[1])) { fail("this account is an administrator; the playtest needs a standard account"); ok = false; }
		if (Files.exists(s.realHome.resolve(".runelite"))) { fail("this account has its own RuneLite folder (" + home(s.realHome.resolve(".runelite")) + "); use a fresh test account"); ok = false; }
		String local = s.environment.get("LOCALAPPDATA");
		if (s.windows && (local == null || Files.exists(Paths.get(local, "RuneLite")))) { fail("RuneLite is installed in this account (or LOCALAPPDATA is unknown)"); ok = false; }
		if (ok) pass("dedicated standard test account " + f[0]);
	}

	/** {name, administrator member, elevated now}; null where unreadable. */
	static String[] accountFacts(Settings st) {
		if (st.windows) {
			String name = st.environment.get("USERNAME");
			String groups = st.command.apply(Arrays.asList("whoami.exe", "/groups"));
			if (groups == null || groups.startsWith("EXIT ")) return new String[] {name, null, null};
			String admin = groups.contains(ADMINISTRATORS_SID) ? "yes" : "no";
			String elevated = null;
			if (groups.contains(INTEGRITY_LABEL_PREFIX)) {
				elevated = "no";
				for (String label : ELEVATED_LABELS) if (java.util.regex.Pattern.compile("(?<![0-9-])" + java.util.regex.Pattern.quote(label) + "(?![0-9])").matcher(groups).find()) elevated = "yes";
			}
			return new String[] {name, admin, elevated};
		}
		String id = st.command.apply(Arrays.asList("id", "-u"));
		String root = id == null || id.startsWith("EXIT ") ? null : "0".equals(id.trim()) ? "yes" : "no";
		return new String[] {System.getProperty("user.name"), root, root};
	}

	private void checkProcesses() {
		List<String> running = new ArrayList<>();
		for (String n : s.processes.get()) {
			String b = n.toLowerCase(java.util.Locale.ROOT);
			boolean launcher = b.equals("jagexlauncher") || b.equals("jagexlauncher.exe");
			if (launcher && s.play) { jagexLauncherOpen = true; continue; }
			if (b.equals("runelite") || b.equals("runelite.exe") || launcher) running.add(n);
		}
		if (s.play) {
			if (running.isEmpty()) pass("your normal RuneLite is not running" + (jagexLauncherOpen ? "; the Jagex Launcher is open (allowed in PLAY)" : ""));
			else fail("close your normal RuneLite first (running: " + running + "); PLAY uses the same RuneLite folder. The Jagex Launcher may stay open");
		} else if (running.isEmpty()) pass("RuneLite and the Jagex Launcher are not running");
		else fail("close RuneLite and the Jagex Launcher first (running: " + running + ")");
	}

	private boolean jagexLauncherOpen;

	static List<String> processNames() {
		List<String> out = new ArrayList<>();
		ProcessHandle.allProcesses().forEach(h -> h.info().command().ifPresent(c -> out.add(Paths.get(c).getFileName().toString())));
		return out;
	}

	private void checkIsolationJar() {
		if (s.isolationSha == null) { fail("run the launcher from its JAR (the preferences-isolation JAR identity is in its manifest)"); return; }
		try {
			if (!Files.isRegularFile(s.isolationJar)) { fail("preferences-isolation JAR missing; run the prepare step"); return; }
			if (!s.isolationSha.equals(sha256(s.isolationJar))) fail("preferences-isolation JAR changed since the launcher was built");
			else pass("preferences-isolation JAR " + shortSha(s.isolationSha));
		} catch (IOException e) {
			fail("preferences-isolation JAR unreadable: " + e.getMessage());
		}
	}

	/** The approved art is required: without it the owner would see the rejected prototype look again. */
	private void checkArt() {
		// The owner wrapper always passes it (and refuses to start without it); a bare developer run may omit it.
		if (s.art == null) { info("no --art: the approved artwork pack (" + ART_PACK_NAME + ") is not loaded; panels use the prototype painting"); return; }
		try {
			if (!Files.isRegularFile(s.art)) { fail("approved art pack not found: " + home(s.art) + " (copy " + ART_PACK_NAME + " into the private inputs folder)"); return; }
			if (s.art.toAbsolutePath().normalize().startsWith(s.repo)) { fail("approved art pack is inside the repository; keep it outside (private)"); return; }
			String d = sha256(s.art);
			if (ART_PACK_SHA256.equals(d)) pass("approved art pack is the accepted one (" + shortSha(d) + ")");
			else fail("approved art pack is not the accepted one (" + shortSha(d) + ")");
		} catch (IOException e) {
			fail("approved art pack unreadable: " + e.getMessage());
		}
	}

	private void checkLaneInputs() {
		if (s.laneInputs == null) { info("no --lane-inputs: lane panels are not loaded (every route shows its placeholder)"); return; }
		try {
			if (!Files.isRegularFile(s.laneInputs)) { fail("lane inputs ZIP not found: " + home(s.laneInputs)); return; }
			if (s.laneInputs.toAbsolutePath().normalize().startsWith(s.repo)) { fail("lane inputs ZIP is inside the repository; keep it outside (private)"); return; }
			String d = sha256(s.laneInputs);
			if (LANE_INPUTS_SHA256.equals(d)) pass("lane inputs ZIP is the accepted one (" + shortSha(d) + ")");
			else fail("lane inputs ZIP is not the accepted one (" + shortSha(d) + ")");
		} catch (IOException e) {
			fail("lane inputs ZIP unreadable: " + e.getMessage());
		}
	}

	/** Runs a command; null on any failure. The first line of the result is "EXIT n". */
	static String run(List<String> cmd) {
		try {
			Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			if (!p.waitFor(30, TimeUnit.SECONDS)) { p.destroyForcibly(); return null; }
			return p.exitValue() == 0 ? out : "EXIT " + p.exitValue() + "\n" + out;
		} catch (IOException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	static String ownManifest(String attribute) {
		try {
			// Started as "java -jar raccoon-r02-launcher.jar": the class path is exactly that JAR.
			String cp = System.getProperty("java.class.path", "");
			if (cp.isEmpty() || cp.contains(File.pathSeparator) || !cp.endsWith(".jar")) return null;
			Path p = Paths.get(cp);
			if (!Files.isRegularFile(p)) return null;
			try (java.util.jar.JarFile j = new java.util.jar.JarFile(p.toFile())) {
				java.util.jar.Manifest m = j.getManifest();
				return m == null ? null : m.getMainAttributes().getValue(attribute);
			}
		} catch (Exception e) {
			return null;
		}
	}

	// ---------------------------------------------------------------- protected-location snapshot

	/** Protected locations outside the profile, by fingerprint. {@code incomplete} lists what could not be read. */
	static final class Snapshot {
		final Map<String, String> entries = new TreeMap<>();
		final List<String> incomplete = new ArrayList<>();

		List<String> changes(Snapshot after) {
			List<String> out = new ArrayList<>();
			for (String k : entries.keySet()) if (!entries.get(k).equals(after.entries.get(k))) out.add(k);
			for (String k : after.entries.keySet()) if (!entries.containsKey(k)) out.add(k);
			return out;
		}
	}

	private static final int TREE_LIMIT = 200_000;

	/**
	 * What the playtest must never change: everything under the account's home (recursively, except the launcher's own
	 * folder, the profile and its lock), APPDATA and LOCALAPPDATA recursively where they are outside the home, the shared
	 * Java preferences (Windows registry key, values included; elsewhere ~/.java/.userPrefs by content), and on Windows
	 * the presence of the RuneLite SessionStore credential (never read). Links and junctions are recorded by target and
	 * never followed. On Windows the registry hive files (NTUSER.DAT*, UsrClass.dat*) are not compared as files: they
	 * are HKCU itself, which the OS rewrites constantly; the Java preferences key inside it is compared above.
	 * Anything unreadable is listed in {@code incomplete}, which refuses a launch before it starts and latches after it.
	 */
	Snapshot snapshot() {
		Snapshot sn = new Snapshot();
		Path h = s.realHome.toAbsolutePath().normalize();
		List<Path> skip = Arrays.asList(h.resolve(".raccoon-r02-playtest"), s.profile.toAbsolutePath().normalize(), lockPath().toAbsolutePath().normalize());
		boolean scoped = ordinaryAccount();
		if (scoped) {
			// An ordinary account's home and AppData change constantly (browsers, sync, Windows). Watch what RuneLite and
			// Jagex use, recursively, and any new or removed top-level entry where a stray per-user write would land.
			top(sn, "home", h, skip);
			for (String d : RUNELITE_HOME_DIRS) tree(sn, "home/" + d, h.resolve(d), skip, false);
		} else {
			tree(sn, "home", h, skip, false);
		}
		if (s.windows) {
			String reg = s.command.apply(Arrays.asList("reg.exe", "query", "HKCU\\Software\\JavaSoft\\Prefs", "/s"));
			if (reg == null) sn.incomplete.add("java-preferences");
			else if (reg.startsWith("EXIT ") && reg.toLowerCase(java.util.Locale.ROOT).contains("unable to find")) sn.entries.put("java-preferences", "absent");
			else if (reg.startsWith("EXIT ")) sn.incomplete.add("java-preferences");
			else sn.entries.put("java-preferences", sha256(reg.getBytes(StandardCharsets.UTF_8)));
			String keys = s.command.apply(Arrays.asList("cmdkey.exe", "/list"));
			if (keys == null || keys.startsWith("EXIT ")) sn.incomplete.add("credential-manager");
			else sn.entries.put(CREDENTIAL_ENTRY, keys.contains("RuneLite SessionStore") ? "present" : "absent");
			for (String v : new String[] {"LOCALAPPDATA", "APPDATA"}) {
				String d = s.environment.get(v);
				if (d == null) { sn.incomplete.add(v); continue; }
				Path dir = Paths.get(d).toAbsolutePath().normalize();
				if (scoped) {
					List<Path> vskip = skip;
					if (s.play) {
						// PLAY: the Jagex Launcher may be open and owns these two folders; neither is entered nor counted.
						vskip = new ArrayList<>(skip);
						for (String n : JAGEX_LAUNCHER_APP_DIRS) vskip.add(dir.resolve(n));
					}
					top(sn, v, dir, vskip);
					for (String n : RUNELITE_APP_DIRS) if (!(s.play && JAGEX_LAUNCHER_APP_DIRS.contains(n))) tree(sn, v + "/" + n, dir.resolve(n), skip, false);
				} else if (!dir.startsWith(h)) tree(sn, v, dir, skip, false);
			}
		} else {
			tree(sn, "java-preferences", h.resolve(".java/.userPrefs"), skip, true);
		}
		return sn;
	}

	/** A snapshot that can never throw: any failure becomes an incomplete snapshot, which refuses or latches. */
	Snapshot safeSnapshot() {
		try {
			return snapshot();
		} catch (RuntimeException | Error e) {
			Snapshot sn = new Snapshot();
			sn.incomplete.add("snapshot failed (" + e.getClass().getSimpleName() + ")");
			return sn;
		}
	}

	/**
	 * The direct entries of {@code root} by presence and kind only (file, folder, link target, other), never followed:
	 * a new or removed entry is a change, an ordinary file's own updates are not. Registry hive files are left out.
	 */
	private void top(Snapshot sn, String label, Path root, List<Path> skip) {
		if (!Files.exists(root, java.nio.file.LinkOption.NOFOLLOW_LINKS)) { sn.entries.put(label + "/", "absent"); return; }
		List<Path> kids = new ArrayList<>();
		try (java.nio.file.DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
			for (Path k : ds) kids.add(k);
		} catch (IOException e) {
			sn.incomplete.add(label + "/.");
			return;
		}
		for (Path k : kids) {
			if (skip.contains(k.toAbsolutePath().normalize())) continue;
			String name = k.getFileName().toString();
			BasicFileAttributes a;
			try {
				a = Files.readAttributes(k, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
			} catch (IOException e) {
				sn.incomplete.add(label + "/" + name);
				continue;
			}
			if (s.windows && !a.isDirectory() && HIVE.matcher(name).matches()) continue;
			String v;
			if (a.isSymbolicLink()) {
				String target;
				try { target = Files.readSymbolicLink(k).toString(); } catch (IOException | UnsupportedOperationException x) { target = "?"; }
				v = "link:" + target;
			} else if (a.isOther()) v = "other";
			else v = a.isDirectory() ? "dir" : "file";
			sn.entries.put(label + "/" + name + " (entry)", v);
		}
	}

	private static final Pattern HIVE = Pattern.compile("(?i)^(ntuser|usrclass)\\.(dat|ini|pol).*");

	private void tree(Snapshot sn, String label, Path root, List<Path> skip, boolean content) {
		if (!Files.exists(root, java.nio.file.LinkOption.NOFOLLOW_LINKS)) { sn.entries.put(label, "absent"); return; }
		Walk w = walk(root, skip, s.windows ? HIVE : null);
		for (String u : w.unreadable) sn.incomplete.add(label + "/" + u);
		if (w.truncated) sn.incomplete.add(label + " (more than " + TREE_LIMIT + " entries)");
		for (Map.Entry<String, BasicFileAttributes> e : w.entries.entrySet()) {
			BasicFileAttributes a = e.getValue();
			String key = e.getKey().isEmpty() ? label : label + "/" + e.getKey();
			String v;
			if (a.isSymbolicLink()) {
				String target;
				try { target = Files.readSymbolicLink(root.resolve(e.getKey())).toString(); } catch (IOException | UnsupportedOperationException x) { target = "?"; }
				v = "link:" + target;
			} else if (a.isOther()) v = "other:" + a.lastModifiedTime().toMillis();
			else if (a.isDirectory()) v = "dir";
			else {
				v = a.size() + ":" + a.lastModifiedTime().toMillis();
				if (content) {
					try { v += ":" + sha256(root.resolve(e.getKey())); } catch (IOException x) { sn.incomplete.add(key); }
				}
			}
			sn.entries.put(key, v);
		}
	}

	/** Every entry under a root, by '/'-separated relative path ("" = the root), read without following any link. */
	static final class Walk {
		final Map<String, BasicFileAttributes> entries = new TreeMap<>();
		final List<String> unreadable = new ArrayList<>();
		boolean truncated;
	}

	/**
	 * Walks {@code root} without following links: a symbolic link, junction or other reparse point is reported and never
	 * entered. {@code skip} paths are left out entirely; {@code ignoreNames} (or null) leaves out files by name.
	 */
	static Walk walk(Path root, List<Path> skip, Pattern ignoreNames) {
		Walk w = new Walk();
		java.util.ArrayDeque<Path> todo = new java.util.ArrayDeque<>();
		todo.push(root);
		while (!todo.isEmpty()) {
			Path x = todo.pop();
			String rel = root.relativize(x).toString().replace('\\', '/');
			if (skip != null && skip.contains(x)) continue;
			BasicFileAttributes a;
			try {
				a = Files.readAttributes(x, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
			} catch (IOException e) {
				w.unreadable.add(rel.isEmpty() ? "." : rel);
				continue;
			}
			if (ignoreNames != null && !rel.isEmpty() && !a.isDirectory() && ignoreNames.matcher(x.getFileName().toString()).matches()) continue;
			w.entries.put(rel, a);
			if (w.entries.size() > TREE_LIMIT) { w.truncated = true; return w; }
			if (a.isSymbolicLink() || a.isOther() || !a.isDirectory()) continue;
			List<Path> kids = new ArrayList<>();
			try (java.nio.file.DirectoryStream<Path> ds = Files.newDirectoryStream(x)) {
				for (Path k : ds) kids.add(k);
			} catch (IOException e) {
				w.unreadable.add(rel.isEmpty() ? "." : rel);
				continue;
			}
			Collections.sort(kids);
			for (int i = kids.size() - 1; i >= 0; i--) todo.push(kids.get(i));
		}
		return w;
	}
	static boolean isOurs(Path profile) { return isOurs(profile, MARKER_CONTENT); }

	static boolean isOurs(Path profile, String content) {
		try {
			Path m = profile.resolve(MARKER);
			return Files.isRegularFile(m) && content.equals(new String(Files.readAllBytes(m), StandardCharsets.UTF_8));
		} catch (IOException e) {
			return false;
		}
	}

	static List<String> signInFiles(Path profile) {
		List<String> out = new ArrayList<>();
		for (String f : SIGN_IN_FILES) if (Files.exists(profile.resolve(f))) out.add(f);
		// The developer client's Jagex sign-in helper keeps its WebView2 browser data (cookies) in java.io.tmpdir.
		try (java.util.stream.Stream<Path> st = Files.isDirectory(profile.resolve("tmp")) ? Files.list(profile.resolve("tmp")) : java.util.stream.Stream.empty()) {
			st.filter(x -> x.getFileName().toString().startsWith("runelite_jagexauth")).forEach(x -> out.add("tmp/" + x.getFileName()));
		} catch (IOException e) {
			out.add("tmp (unreadable)");
		}
		return out;
	}

	// ---------------------------------------------------------------- launch and teardown

	/** Per-user folders redirected into the profile, by environment variable (relative to the profile). */
	static final List<String[]> PROFILE_ROOTS = Collections.unmodifiableList(Arrays.asList(
		new String[] {"TEMP", "tmp"}, new String[] {"TMP", "tmp"}, new String[] {"TMPDIR", "tmp"},
		new String[] {"USERPROFILE", ""}, new String[] {"HOME", ""},
		new String[] {"APPDATA", "AppData/Roaming"}, new String[] {"LOCALAPPDATA", "AppData/Local"},
		new String[] {"XDG_CONFIG_HOME", ".config"}, new String[] {"XDG_DATA_HOME", ".local/share"},
		new String[] {"XDG_CACHE_HOME", ".cache"}, new String[] {"XDG_STATE_HOME", ".local/state"}));

	/**
	 * The child's environment: inherited, minus Jagex launcher session variables and injected JVM options, with every
	 * per-user folder (temporary files, the user profile, roaming and local application data, the XDG folders and on
	 * Windows HOMEDRIVE/HOMEPATH) pointing into the profile. Native helpers that ignore java.io.tmpdir and user.home
	 * (the Jagex sign-in WebView2, toolkit caches) then write there too; the snapshot catches any that do not.
	 */
	Map<String, String> childEnvironment(List<String> removed) {
		Map<String, String> env = new LinkedHashMap<>();
		for (Map.Entry<String, String> e : s.environment.entrySet()) {
			String k = e.getKey();
			String u = k.toUpperCase(java.util.Locale.ROOT);
			if (u.startsWith(STRIPPED_PREFIX) || STRIPPED_EXACT.contains(u)) { removed.add(k); continue; }
			env.put(k, e.getValue());
		}
		Collections.sort(removed);
		// PLAY runs in the owner's own folders: nothing is redirected, only the variables above are removed.
		if (s.play) return env;
		Path prof = s.profile.toAbsolutePath().normalize();
		for (String[] r : PROFILE_ROOTS) put(env, r[0], (r[1].isEmpty() ? prof : prof.resolve(r[1])).toString());
		if (s.windows) {
			String root = prof.getRoot() == null ? "" : prof.getRoot().toString();
			String drive = root.endsWith("\\") || root.endsWith("/") ? root.substring(0, root.length() - 1) : root;
			put(env, "HOMEDRIVE", drive);
			put(env, "HOMEPATH", prof.toString().substring(drive.length()));
		}
		return env;
	}

	/** Sets a variable, replacing any differently-cased copy (Windows variable names are case-insensitive). */
	private static void put(Map<String, String> env, String name, String value) {
		env.keySet().removeIf(k -> k.equalsIgnoreCase(name));
		env.put(name, value);
	}

	/** The folders the child is pointed at, created before it starts. */
	List<Path> profileFolders() {
		List<Path> out = new ArrayList<>();
		Path prof = s.profile.toAbsolutePath().normalize();
		out.add(prof.resolve("java-prefs"));
		for (String[] r : PROFILE_ROOTS) if (!r[1].isEmpty() && !out.contains(prof.resolve(r[1]))) out.add(prof.resolve(r[1]));
		return out;
	}
	Path runDir(String runId) {
		if (s.play) return playRoot().resolve("play-runs").resolve(runId);
		return s.profile.toAbsolutePath().normalize().resolve(".runelite").resolve("raccoon-r02-playtest").resolve(runId);
	}

	List<String> childCommand(String runId) {
		List<String> c = new ArrayList<>();
		c.add(javaExe().toString());
		c.add("-ea");
		c.add("-XX:+DisableAttachMechanism");
		c.addAll(OFFICIAL_JVM_OPTIONS);
		c.add(STABLE_COMPILER_THREADS);
		c.add("-XX:ErrorFile=" + runDir(runId).resolve(CRASH_REPORT_PATTERN));
		if (s.windows) c.addAll(OFFICIAL_WINDOWS_JAVA2D);
		if (s.play) {
			// The owner's own home and RuneLite folder, as with Burrow's developer client (user.home stated, not redirected).
			c.add("-Duser.home=" + s.realHome.toAbsolutePath().normalize());
			c.add("-Draccoon.r02.profile=" + s.realHome.toAbsolutePath().normalize());
		} else {
			c.add("-Duser.home=" + s.profile);
			c.add("-Djava.io.tmpdir=" + s.profile.resolve("tmp"));
			c.add("-Djava.util.prefs.PreferencesFactory=" + ISOLATION_MAIN_FACTORY);
			c.add("-Draccoon.r02.prefsDir=" + s.profile.resolve("java-prefs"));
			c.add("-Draccoon.r02.profile=" + s.profile);
		}
		c.add("-Draccoon.r02.package=" + s.packageDir);
		if (s.laneInputs != null) c.add("-Draccoon.r02.laneInputs=" + s.laneInputs);
		if (s.art != null) c.add("-Draccoon.r02.art=" + s.art);
		c.add("-Draccoon.r02.run=" + runId);
		c.add("-Draccoon.r02.mode=" + (s.play ? "play" : "review"));
		c.add("-Draccoon.r02.commit=" + commit);
		c.add("-Draccoon.r02.host.sha256=" + hostSha);
		c.add("-Draccoon.r02.lock.sha256=" + lockDigest);
		c.addAll(scaleProperties());
		List<String> mixing = awtMixingProperties();
		if (mixing != null) c.addAll(mixing);
		StringBuilder cp = new StringBuilder(s.isolationJar.toString()).append(File.pathSeparatorChar).append(host.path);
		for (Entry e : jars) cp.append(File.pathSeparatorChar).append(e.path);
		c.add("-cp");
		c.add(cp.toString());
		c.add(MAIN_CLASS);
		c.addAll(CLIENT_ARGS);
		return c;
	}

	/** Verifies, prepares the profile, starts the client and waits. Returns the process exit code (1 = refused). */
	public int launch() throws IOException, InterruptedException {
		if (s.play) return launchOwn();
		if (!check(true)) return 1;
		if (!acquireLock()) return 1;
		try {
			// Re-judged under the lock: nothing may have changed the profile between the check and now.
			String problem = profileProblem();
			if (problem != null) { s.out.println("RESULT: REFUSED (" + problem + ")"); return 1; }
			Path profile = s.profile.toAbsolutePath().normalize();
			Files.createDirectories(profile);
			if (!Files.exists(profile.resolve(MARKER), java.nio.file.LinkOption.NOFOLLOW_LINKS))
				Files.write(profile.resolve(MARKER), marker().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
			if (!isOurs(profile, marker())) { s.out.println("RESULT: REFUSED (profile marker)"); return 1; }
			for (Path f : profileFolders()) Files.createDirectories(f);
			List<String> unsafe = unsafeEntries(profile);
			if (!unsafe.isEmpty()) { s.out.println("RESULT: REFUSED (the profile contains links, junctions or other redirections " + first(unsafe) + ")"); return 1; }
			s.phase.accept("launch:checked");
			Snapshot before = safeSnapshot();
			if (!before.incomplete.isEmpty()) {
				s.out.println("RESULT: REFUSED (protected locations could not be read: " + first(before.incomplete) + ")");
				return 1;
			}
			// An ordinary account may have its own RuneLite (or a Burrow developer client) open: if a watched location is
			// already changing before the client starts, refuse now instead of latching after the run.
			List<String> moving = ordinaryAccount() && checked != null ? checked.changes(before) : Collections.<String>emptyList();
			if (!moving.isEmpty()) {
				s.out.println("RESULT: REFUSED (your RuneLite folders changed while the playtest was being checked " + first(moving)
					+ "; close every RuneLite window, including a Burrow developer client, and the Jagex Launcher, then retry)");
				return 1;
			}
			String runId = "run-" + ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			Path runDir = runDir(runId);
			Files.createDirectories(runDir);
			List<String> removed = new ArrayList<>();
			ProcessBuilder pb = new ProcessBuilder(childCommand(runId));
			pb.environment().clear();
			pb.environment().putAll(childEnvironment(removed));
			pb.directory(profile.toFile());
			pb.redirectErrorStream(true);
			pb.redirectOutput(runDir.resolve("client-console.log").toFile());
			List<String> rec = new ArrayList<>(report);
			rec.add("INFO  run " + runId);
			rec.add("INFO  environment removed from the client: " + (removed.isEmpty() ? "none" : String.join(", ", removed)));
			List<String> redirected = new ArrayList<>();
			for (String[] r : PROFILE_ROOTS) redirected.add(r[0]);
			if (s.windows) { redirected.add("HOMEDRIVE"); redirected.add("HOMEPATH"); }
			rec.add("INFO  per-user folders pointed into the profile: " + String.join(", ", redirected));
			rec.add("INFO  client arguments " + CLIENT_ARGS);
			rec.add("INFO  lock reviewed: " + ("yes".equals(lockReviewed) ? "yes" : "no"));
			rec.add("INFO  protected entries watched: " + before.entries.size());
			writeRecord(runDir, rec, null);
			Thread hook = new Thread(this::terminate, "raccoon-r02-teardown");
			Runtime.getRuntime().addShutdownHook(hook);
			s.out.println("Starting RuneLite " + RUNELITE_VERSION + " with the R02 playtest host (" + runId + "). Close the client window to finish.");
			if (s.play) s.out.println("PLAY: in RuneLite's right-hand sidebar click the Jagex Accounts button, sign in with your Jagex account"
				+ " (first time only), then click your character. Raccoon shows only your own live values while you are logged in.");
			int rc;
			ModuleWatch modules = null;
			long pid = -1;
			try {
				child = pb.start();
				pid = child.pid();
				if (s.windows) modules = new ModuleWatch(pid);
				rc = child.waitFor();
			} finally {
				if (modules != null) modules.stop();
				terminate();
				try { Runtime.getRuntime().removeShutdownHook(hook); } catch (IllegalStateException ignored) { }
			}
			// Still under the instance lock: no other launch or wipe can touch the profile while the run is judged.
			s.phase.accept("launch:postflight");
			Snapshot afterSnap = safeSnapshot();
			List<String> changed = before.changes(afterSnap);
			// PLAY: RuneLite creates its own SessionStore key the first time it saves a sign-in (absent -> present only).
			if (s.play && "absent".equals(before.entries.get(CREDENTIAL_ENTRY)) && "present".equals(afterSnap.entries.get(CREDENTIAL_ENTRY))) {
				changed.remove(CREDENTIAL_ENTRY);
				rec.add("INFO  RuneLite created its SessionStore key in Credential Manager (first saved sign-in); it was not read");
			}
			List<String> after = signInFiles(profile);
			rec.add("INFO  client exit code " + rc);
			List<String> crash = crashDiagnostics(runDir, pid, rc, modules == null ? null : modules.last());
			rec.addAll(crash);
			boolean isolated = changed.isEmpty() && afterSnap.incomplete.isEmpty();
			if (isolated) rec.add("PASS  protected locations outside the profile unchanged (" + before.entries.size() + " entries)");
			else {
				rec.add("FAIL  protected locations changed " + changed + (afterSnap.incomplete.isEmpty() ? "" : " or unreadable " + afterSnap.incomplete) + ": launcher latched");
				Files.createDirectories(latchFile().getParent());
				Files.write(latchFile(), ("Playtest " + runId + " changed or could not re-read protected locations outside its profile.\n"
					+ "Changed: " + changed + "\nUnreadable: " + afterSnap.incomplete + "\nSend " + home(runDir) + " to Solis. Only the reviewer removes this file.\n")
					.getBytes(StandardCharsets.UTF_8));
			}
			if (s.play) rec.add("INFO  PLAY profile sign-in files kept: " + after.size() + " (play-wipe removes them)");
			else if (after.isEmpty()) rec.add("PASS  no sign-in files left in the profile");
			else rec.add("WARN  sign-in files now in the profile " + after + ": run wipe before sharing or reusing it");
			rec.add("INFO  launcher exit code " + (isolated ? rc : EXIT_ISOLATION_FAILED));
			writeRecord(runDir, rec, after);
			s.out.println("Finished (client exit " + rc + ", launcher exit " + (isolated ? rc : EXIT_ISOLATION_FAILED) + "). Run record: " + home(runDir));
			if (!s.play && !after.isEmpty()) s.out.println("WARNING: the profile now holds sign-in files " + after + ". Run the wipe step.");
			if (Files.exists(latchFile())) s.out.println("STOPPED: something outside the playtest profile changed. Send the run record to Solis; no further launches.");
			if (nativeCrash(rc, s.windows) || hasCrashReport(crash)) {
				s.out.println("CRASH: the client stopped abnormally (" + describeExit(rc, s.windows) + "). Crash diagnostics are in " + home(runDir) + ":");
				for (String line : crash) if (!line.startsWith("INFO  host:")) s.out.println("  " + line);
				s.out.println("Send that folder to Solis. A JVM crash report (jvm_crash_pid_*.log), if present, lists your environment variables and"
					+ " folder paths (never passwords or Jagex tokens: those are removed before the client starts); look it over first if you wish.");
			}
			// A failed isolation check is a failed run even when the client itself exited successfully.
			return isolated ? rc : EXIT_ISOLATION_FAILED;
		} finally {
			releaseLock();
		}
	}

	// ------------------------------------------------------------------ crash diagnostics (owner playtest, 28 Nov 2026)

	/** Whether the exit code is a Windows NTSTATUS failure (the process died in native code, not through System.exit). */
	static boolean nativeCrash(int rc, boolean windows) {
		return windows && (rc & 0xF0000000) == 0xC0000000;
	}

	static String describeExit(int rc, boolean windows) {
		if (rc == 0) return "exit code 0, normal";
		if (nativeCrash(rc, windows)) {
			String hex = String.format("0x%08X", rc);
			String what;
			switch (hex) {
				case "0xC0000005": what = "access violation in native code"; break;
				case "0xC00000FD": what = "stack overflow in native code"; break;
				case "0xC0000409": what = "stack buffer overrun / fail-fast in native code"; break;
				case "0xC000001D": what = "illegal instruction in native code"; break;
				case "0xC0000374": what = "heap corruption in native code"; break;
				default: what = "Windows native failure";
			}
			return "exit code " + rc + " = " + hex + ", " + what + "; the JVM did not handle it";
		}
		return "exit code " + rc;
	}

	/** {module, offset, exception code, raw event} of the Windows Application Error event for {@code pid}, or null. */
	static String[] applicationError(String wevtutilText, long pid) {
		if (wevtutilText == null || pid < 0) return null;
		for (String ev : wevtutilText.split("(?m)^Event\\[")) {
			String low = ev.toLowerCase(java.util.Locale.ROOT);
			// Some Windows builds print the id as 0x0x...; compare numerically.
			java.util.regex.Matcher pm = Pattern.compile("faulting process id:\\s*(?:0x)+0*([0-9a-f]+)").matcher(low);
			if (!pm.find()) continue;
			try { if (Long.parseLong(pm.group(1), 16) != pid) continue; } catch (NumberFormatException e) { continue; }
			String module = field(ev, "Faulting module name:\\s*([^,\\r\\n]+)"), offset = field(ev, "Fault offset:\\s*(0x[0-9A-Fa-f]+)"),
				code = field(ev, "Exception code:\\s*(0x[0-9A-Fa-f]+)");
			// Only the technical fields: the raw event also names the Windows user, computer, SID and full paths.
			String summary = "Windows Application Error (event 1000) for the client process " + pid + "\n"
				+ "Faulting application name: " + field(ev, "Faulting application name:\\s*([^,\\r\\n]+)") + ", version " + field(ev, "Faulting application name:[^,]*,\\s*version:\\s*([^,\\r\\n]+)") + "\n"
				+ "Faulting module name: " + module + ", version " + field(ev, "Faulting module name:[^,]*,\\s*version:\\s*([^,\\r\\n]+)") + "\n"
				+ "Exception code: " + code + "\nFault offset: " + offset + "\n";
			return new String[] {module, offset, code, summary};
		}
		return null;
	}

	private static String field(String text, String regex) {
		java.util.regex.Matcher m = Pattern.compile(regex).matcher(text);
		return m.find() ? m.group(1).trim() : "?";
	}

	/** lwjgl.dll+0x10c5: LWJGL 3.3.2's DllMain thread-detach call through a JavaVM pointer JNI_OnLoad has not set. */
	static boolean knownLwjglDetachCrash(String module, String offset) {
		if (module == null || offset == null || !module.trim().equalsIgnoreCase("lwjgl.dll")) return false;
		try {
			return Long.parseLong(offset.trim().replaceFirst("^0[xX]", ""), 16) == 0x10c5L;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	/** Module file names from {@code tasklist /m /fo csv /nh} output (the last field of each row). */
	static List<String> modulesFrom(String csv) {
		List<String> out = new ArrayList<>();
		if (csv == null || csv.startsWith("EXIT ")) return out;
		Pattern row = Pattern.compile("^\"[^\"]*\",\"[0-9]+\",\"([^\"]*)\"\\s*$");
		for (String line : csv.split("\\R")) {
			java.util.regex.Matcher m = row.matcher(line.trim());
			if (!m.matches()) continue;
			for (String mod : m.group(1).split(",")) if (!mod.trim().isEmpty() && !mod.trim().equalsIgnoreCase("N/A")) out.add(mod.trim());
		}
		return out;
	}

	/** The loaded modules RuneLite's official launcher would have refused (overlay and monitoring hooks). */
	static List<String> blockedModules(List<String> modules) {
		List<String> out = new ArrayList<>();
		for (String m : modules) for (String b : OFFICIAL_BLOCKED_DLLS) if (b.equalsIgnoreCase(m) && !out.contains(b)) out.add(b);
		return out;
	}

	static boolean hasCrashReport(List<String> lines) {
		for (String l : lines) if (l.startsWith("FAIL  JVM crash report")) return true;
		return false;
	}

	/** After the client exits: exit meaning, JVM crash reports, the Windows Application Error event, loaded modules, host preload line. */
	List<String> crashDiagnostics(Path runDir, long pid, int rc, String modulesCsv) {
		List<String> out = new ArrayList<>();
		out.add("INFO  client exit: " + describeExit(rc, s.windows));
		List<Path> reports = new ArrayList<>();
		Path prof = s.profile.toAbsolutePath().normalize();
		for (Path dir : s.play ? new Path[] {runDir, s.realHome.toAbsolutePath().normalize()} : new Path[] {runDir, prof, prof.resolve("tmp")}) {
			try (java.util.stream.Stream<Path> st = Files.list(dir)) {
				st.filter(f -> f.getFileName().toString().matches("(hs_err_pid|jvm_crash_pid_)[0-9]+\\.log") && Files.isRegularFile(f, java.nio.file.LinkOption.NOFOLLOW_LINKS))
					.sorted().forEach(reports::add);
			} catch (IOException ignored) {
				// absent folder: nothing to report
			}
		}
		for (Path r : reports) out.add("FAIL  JVM crash report " + home(r));
		if (reports.isEmpty()) out.add("INFO  no JVM crash report (searched the run folder, the profile and its tmp folder)" + (nativeCrash(rc, s.windows)
			? "; consistent with a crash the JVM could not handle (for example inside a DLL's DllMain under the loader lock)" : ""));
		if (nativeCrash(rc, s.windows)) {
			String[] ev = null;
			// Windows Error Reporting writes the event shortly after the process ends.
			for (int i = 0; i < 6 && ev == null; i++) {
				ev = applicationError(s.command.apply(Arrays.asList("wevtutil.exe", "qe", "Application", "/q:*[System[(EventID=1000)]]", "/c:40", "/rd:true", "/f:text")), pid);
				if (ev == null) try { Thread.sleep(i == 0 ? 500 : 2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
			}
			if (ev == null) out.add("INFO  no Windows Application Error event found for process " + pid);
			else {
				out.add("INFO  Windows Application Error: module " + ev[0] + ", offset " + ev[1] + ", exception " + ev[2] + " (windows-application-error.txt)");
				try { Files.write(runDir.resolve("windows-application-error.txt"), ev[3].getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { }
				if (knownLwjglDetachCrash(ev[0], ev[1])) out.add("INFO  signature: LWJGL 3.3.2 DllMain thread-detach before JNI_OnLoad (lwjgl.dll+0x10c5), see " + STABLE_COMPILER_THREADS + " and NativePreload");
			}
		}
		if (modulesCsv != null) {
			List<String> mods = modulesFrom(modulesCsv);
			try { Files.write(runDir.resolve("client-modules.txt"), (String.join("\n", mods) + "\n").getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { }
			List<String> blocked = blockedModules(mods);
			out.add("INFO  client modules recorded: " + mods.size() + " (client-modules.txt)");
			if (!blocked.isEmpty()) out.add("WARN  overlay or monitoring DLLs RuneLite's own launcher refuses were loaded into the client: " + blocked
				+ " (close RivaTuner/MSI Afterburner, Nahimic, Overwolf or similar overlays and retry)");
		}
		try {
			for (String line : Files.readAllLines(runDir.resolve("client-console.log"), StandardCharsets.UTF_8))
				if (line.startsWith(PRELOAD_LINE)) out.add("INFO  host: " + line);
		} catch (IOException ignored) {
			// no console log
		}
		return out;
	}

	/** Polls the client's loaded modules (tasklist /m) while it runs; the last answer survives a crash. */
	final class ModuleWatch {
		private final Thread thread;
		private volatile String last;

		ModuleWatch(long pid) {
			thread = new Thread(() -> {
				try {
					Thread.sleep(moduleWatchFirstMillis);
					while (!Thread.currentThread().isInterrupted()) {
						String o = s.command.apply(Arrays.asList("tasklist.exe", "/m", "/fo", "csv", "/nh", "/fi", "PID eq " + pid));
						if (o != null && !o.startsWith("EXIT ") && o.contains("\"")) last = o;
						Thread.sleep(moduleWatchEveryMillis);
					}
				} catch (InterruptedException ignored) {
					// stopped
				}
			}, "raccoon-r02-module-watch");
			thread.setDaemon(true);
			thread.start();
		}

		String last() { return last; }

		void stop() {
			thread.interrupt();
			try { thread.join(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		}
	}

	long moduleWatchFirstMillis = 3000, moduleWatchEveryMillis = 30000;

	/** Takes the single-instance lock (never through a link); false, with the reason printed, when it cannot. */
	private boolean acquireLock() {
		FileChannel ch;
		try {
			ch = openLock();
		} catch (IOException e) {
			s.out.println("RESULT: REFUSED (the playtest instance lock " + home(lockPath()) + " could not be opened as a plain file)");
			return false;
		}
		FileLock l;
		try {
			l = ch.tryLock();
		} catch (java.nio.channels.OverlappingFileLockException | IOException e) {
			l = null;
		}
		if (l == null) {
			try { ch.close(); } catch (IOException ignored) { }
			s.out.println("RESULT: REFUSED (another playtest is already running in this profile)");
			return false;
		}
		lockChannel = ch;
		instanceLock = l;
		return true;
	}

	/** Opens the lock beside the profile, creating its folder, and never following a link at the lock itself. */
	private FileChannel openLock() throws IOException {
		Path l = lockPath();
		Files.createDirectories(l.toAbsolutePath().getParent());
		return FileChannel.open(l, StandardOpenOption.CREATE, StandardOpenOption.WRITE, java.nio.file.LinkOption.NOFOLLOW_LINKS);
	}
	/** Stops the client and every process it started. Idempotent; used by the shutdown hook too. */
	public void terminate() {
		Process p = child;
		if (p == null) return;
		List<ProcessHandle> tree = new ArrayList<>();
		p.toHandle().descendants().forEach(tree::add);
		for (ProcessHandle h : tree) h.destroy();
		p.destroy();
		try {
			if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			p.destroyForcibly();
		}
		for (ProcessHandle h : tree) if (h.isAlive()) h.destroyForcibly();
	}

	/** The single-instance lock shared by launch and wipe: beside the profile, so a wipe can hold it while it deletes. */
	Path lockPath() {
		Path p = s.profile.toAbsolutePath().normalize();
		return p.getFileName() == null ? p.resolve(".raccoon-r02.lock") : p.resolveSibling(p.getFileName() + ".raccoon-r02.lock");
	}

	/** For tests: the running child, or null. */
	Process child() { return child; }

	private void releaseLock() {
		try {
			if (instanceLock != null) instanceLock.release();
			if (lockChannel != null) lockChannel.close();
		} catch (IOException ignored) {
			// the lock dies with the process anyway
		}
		instanceLock = null;
		lockChannel = null;
	}

	private void writeRecord(Path runDir, List<String> lines, List<String> after) throws IOException {
		StringBuilder b = new StringBuilder("R02 playtest launcher record\n");
		for (String l : lines) b.append(l).append('\n');
		Files.write(runDir.resolve("launcher.txt"), b.toString().getBytes(StandardCharsets.UTF_8));
	}

	// ---------------------------------------------------------------- lock and wipe

	/** Writes the lock from the resolved classpath, marked unreviewed. Refuses to overwrite an existing lock. */
	public boolean recordLock() throws IOException {
		if (Files.exists(s.lockFile)) { s.out.println("REFUSED: a lock already exists (" + home(s.lockFile) + "); it is never overwritten"); return false; }
		report.clear();
		failed = false;
		jars.clear();
		if (!Files.isRegularFile(s.classpathFile)) { s.out.println("REFUSED: no resolved classpath; run the prepare step"); return false; }
		host = null;
		String problem = parseClasspath(Files.readAllLines(s.classpathFile, StandardCharsets.UTF_8));
		if (problem != null) { s.out.println("REFUSED: " + problem); return false; }
		for (Entry e : jars) {
			if (verifyFile(e, e.coordinate) == null) { for (String r : report) s.out.println(r); s.out.println("REFUSED"); return false; }
		}
		jars.sort((a, b) -> a.coordinate.compareTo(b.coordinate));
		StringBuilder b = new StringBuilder("# Raccoon R02 playtest classpath lock v1 (RuneLite client runtime classpath, SHA-256)\n");
		b.append("# reviewed: no\n");
		b.append("# Set 'reviewed: yes' only after an independent second resolution produced identical lines.\n");
		b.append("runelite.version=").append(RUNELITE_VERSION).append('\n');
		for (Entry e : jars) b.append(e.sha256).append(' ').append(e.coordinate).append(' ').append(e.path.getFileName()).append('\n');
		Files.createDirectories(s.lockFile.toAbsolutePath().getParent());
		Files.write(s.lockFile, b.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
		s.out.println("Recorded " + jars.size() + " JARs in " + home(s.lockFile) + " (lock " + shortSha(sha256(s.lockFile)) + ", unreviewed)");
		return true;
	}

	/**
	 * Deletes the isolated profile, only if it carries the launcher's marker, holds no link or junction and is not in
	 * use. Everything is validated before the lock file is touched, and the lock is held until the deletion is done.
	 */
	public boolean wipe() throws IOException {
		Path p = s.profile.toAbsolutePath().normalize();
		if (!Files.exists(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) { s.out.println("Nothing to wipe: " + home(p)); return true; }
		String problem = profileProblem();
		if (problem != null) { s.out.println("REFUSED: " + problem + "; nothing deleted"); return false; }
		FileChannel ch;
		try {
			ch = openLock();
		} catch (IOException e) {
			s.out.println("REFUSED: the playtest instance lock " + home(lockPath()) + " could not be opened as a plain file; nothing deleted");
			return false;
		}
		try (FileChannel c = ch) {
			FileLock l;
			try { l = c.tryLock(); } catch (java.nio.channels.OverlappingFileLockException e) { l = null; }
			if (l == null) { s.out.println("REFUSED: a playtest is running in this profile"); return false; }
			try {
				// Re-judged under the lock, so nothing can have been redirected since the first look.
				String again = profileProblem();
				if (again != null) { s.out.println("REFUSED: " + again + "; nothing deleted"); return false; }
				s.phase.accept("wipe:deleting");
				Files.walkFileTree(p, new SimpleFileVisitor<Path>() {
					@Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
						if (a.isSymbolicLink() || a.isOther()) throw new IOException("redirection appeared during the wipe: " + home(d));
						return FileVisitResult.CONTINUE;
					}
					@Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
					@Override public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
						if (e != null) throw e;
						Files.delete(d);
						return FileVisitResult.CONTINUE;
					}
				});
			} finally {
				l.release();
			}
		}
		s.out.println("Wiped " + home(p) + " (Windows Credential Manager entries are never touched; the latch, if any, stays)");
		return true;
	}
	/**
	 * Every entry that is not a plain file or folder at the path it appears to be: symbolic links, Windows junctions and
	 * other reparse points (their real path differs), or anything unreadable. A wipe deletes nothing if any is found,
	 * so it can never follow a redirection out of the profile.
	 */
	static List<String> unsafeEntries(Path profile) {
		List<String> out = new ArrayList<>();
		try {
			Path real = profile.toRealPath();
			Files.walkFileTree(profile, new SimpleFileVisitor<Path>() {
				private void judge(Path x, BasicFileAttributes a) {
					String rel = profile.relativize(x).toString();
					try {
						BasicFileAttributes own = Files.readAttributes(x, BasicFileAttributes.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
						if (own.isSymbolicLink() || own.isOther()) { out.add(rel); return; }
						if (!x.equals(profile) && !x.toRealPath().equals(real.resolve(rel))) out.add(rel);
					} catch (IOException e) {
						out.add(rel + " (unreadable)");
					}
				}
				@Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
					int before = out.size();
					judge(d, a);
					return out.size() > before ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
				}
				@Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) { judge(f, a); return FileVisitResult.CONTINUE; }
				@Override public FileVisitResult visitFileFailed(Path f, IOException e) { out.add(profile.relativize(f) + " (unreadable)"); return FileVisitResult.CONTINUE; }
			});
		} catch (IOException e) {
			out.add("profile (unreadable)");
		}
		return out;
	}

	// ---------------------------------------------------------------- helpers

	Path javaExe() {
		Path bin = s.javaHome.resolve("bin");
		Path win = bin.resolve("java.exe");
		return Files.exists(win) ? win : bin.resolve("java");
	}

	private String git(String... args) throws IOException {
		List<String> c = new ArrayList<>();
		c.add(s.git);
		c.add("-C");
		c.add(s.repo.toString());
		c.addAll(Arrays.asList(args));
		ProcessBuilder pb = new ProcessBuilder(c).redirectErrorStream(true);
		pb.environment().remove("GIT_DIR");
		pb.environment().remove("GIT_WORK_TREE");
		Process p = pb.start();
		StringBuilder out = new StringBuilder();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) out.append(line).append('\n');
		}
		try {
			int rc = p.waitFor();
			if (rc != 0 && !(args.length > 0 && args[0].equals("config"))) throw new IOException("git " + String.join(" ", args) + " failed: " + out.toString().trim());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("interrupted");
		}
		return out.toString();
	}

	/** A path for display with the home folder shown as ~ (records stay free of the user name). */
	String home(Path p) {
		if (p == null) return "-";
		Path real = s.realHome.toAbsolutePath().normalize();
		Path a = p.toAbsolutePath().normalize();
		return a.startsWith(real) ? "~" + File.separator + real.relativize(a) : a.toString();
	}

	static String shortSha(String sha) { return sha == null ? "none" : sha.substring(0, Math.min(12, sha.length())); }

	public static String sha256(Path f) throws IOException {
		MessageDigest d = digest();
		try (InputStream in = Files.newInputStream(f)) {
			byte[] buf = new byte[1 << 16];
			int n;
			while ((n = in.read(buf)) > 0) d.update(buf, 0, n);
		}
		return hex(d.digest());
	}

	public static String sha256(byte[] b) { return hex(digest().digest(b)); }

	private static MessageDigest digest() {
		try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
	}

	private static String hex(byte[] b) {
		StringBuilder s = new StringBuilder();
		for (byte x : b) s.append(String.format("%02x", x));
		return s.toString();
	}
}
