package gg.feral.raccoon.combattest;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the ported Burrow regression tests (unchanged JUnit 5 sources, compiled against Raccoon's offline JUnit shim)
 * against the Java 11 port of Burrow's combat core. Each @Test method gets a fresh instance, @BeforeEach/@AfterEach,
 * a fresh @TempDir (field or parameter, deleted afterwards) and its @Timeout. Arguments: the test class names, or
 * one {@code @file} listing them. Exit status 0 only when every test passed.
 */
public final class BurrowTestRunner {
	private BurrowTestRunner() { }

	public static void main(String[] args) throws Exception {
		gg.feral.burrow.gearlab.TptOptimizerBridge.useGson(new com.google.gson.Gson());
		List<String> classes = new ArrayList<>();
		for (String a : args) {
			if (a.startsWith("@")) for (String l : Files.readAllLines(Path.of(a.substring(1)))) { if (!l.isBlank()) classes.add(l.trim()); }
			else classes.add(a);
		}
		int passed = 0, failed = 0, skipped = 0;
		List<String> failures = new ArrayList<>();
		ExecutorService pool = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "burrow-test"); t.setDaemon(true); return t; });
		for (String cn : classes) {
			Class<?> c = Class.forName(cn);
			if (c.isAnnotationPresent(Disabled.class)) { skipped++; continue; }
			List<Method> tests = new ArrayList<>(), before = new ArrayList<>(), after = new ArrayList<>();
			for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
				for (Method m : k.getDeclaredMethods()) {
					if (m.isAnnotationPresent(Test.class)) tests.add(m);
					if (m.isAnnotationPresent(BeforeEach.class)) before.add(0, m);
					if (m.isAnnotationPresent(AfterEach.class)) after.add(m);
				}
			tests.sort(Comparator.comparing(Method::getName));
			for (Method m : tests) {
				if (m.isAnnotationPresent(Disabled.class)) { skipped++; continue; }
				List<Path> temps = new ArrayList<>();
				String id = c.getSimpleName() + "." + m.getName();
				try {
					Object inst = construct(c);
					for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
						for (Field f : k.getDeclaredFields()) if (f.isAnnotationPresent(TempDir.class) && !Modifier.isStatic(f.getModifiers())) {
							f.setAccessible(true); Path p = Files.createTempDirectory("burrow-test"); temps.add(p); f.set(inst, f.getType() == Path.class ? p : p.toFile());
						}
					for (Method b : before) { b.setAccessible(true); b.invoke(inst); }
					Object[] params = new Object[m.getParameterCount()];
					Parameter[] ps = m.getParameters();
					for (int i = 0; i < ps.length; i++) {
						if (!ps[i].isAnnotationPresent(TempDir.class)) throw new IllegalStateException("unsupported parameter " + ps[i]);
						Path p = Files.createTempDirectory("burrow-test"); temps.add(p); params[i] = ps[i].getType() == Path.class ? p : p.toFile();
					}
					m.setAccessible(true);
					Timeout to = m.getAnnotation(Timeout.class) != null ? m.getAnnotation(Timeout.class) : c.getAnnotation(Timeout.class);
					try {
						if (to == null) m.invoke(inst, params);
						else {
							Future<?> f = pool.submit(() -> { m.invoke(inst, params); return null; });
							try { f.get(to.value(), to.unit()); } catch (TimeoutException e) { f.cancel(true); throw new AssertionError(id + " timed out after " + to.value() + " " + to.unit()); }
							catch (java.util.concurrent.ExecutionException e) { throw e.getCause(); }
						}
					} finally {
						for (Method a : after) { a.setAccessible(true); a.invoke(inst); }
					}
					passed++;
				} catch (Throwable t) {
					Throwable cause = t instanceof InvocationTargetException ? ((InvocationTargetException) t).getTargetException() : t;
					failed++;
					failures.add("FAIL " + id + ": " + cause);
					System.out.println("FAIL " + id + ": " + cause);
					StackTraceElement[] st = cause.getStackTrace();
					for (int i = 0; i < Math.min(6, st.length); i++) System.out.println("    at " + st[i]);
				} finally {
					for (Path p : temps) delete(p);
				}
			}
		}
		System.out.println("BurrowCombatTests: " + passed + " passed, " + failed + " failed, " + skipped + " skipped (" + classes.size() + " classes)");
		System.exit(failed == 0 ? 0 : 1);
	}

	private static Object construct(Class<?> c) throws ReflectiveOperationException {
		java.lang.reflect.Constructor<?> k = c.getDeclaredConstructor();
		k.setAccessible(true);
		return k.newInstance();
	}

	private static void delete(Path root) {
		try {
			Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
				@Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.deleteIfExists(f); return FileVisitResult.CONTINUE; }
				@Override public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException { Files.deleteIfExists(d); return FileVisitResult.CONTINUE; }
			});
		} catch (IOException ignored) { }
	}

}
