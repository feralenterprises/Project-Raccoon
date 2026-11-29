package org.junit.jupiter.api;

import java.util.Arrays;
import java.util.Iterator;
import java.util.Objects;
import java.util.function.Supplier;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.function.ThrowingSupplier;

/** Raccoon offline JUnit 5 shim: the assertion subset the ported Burrow tests use, with JUnit's semantics. */
public final class Assertions {
	private Assertions() { }

	private static String msg(Object m) { return m == null ? null : m instanceof Supplier ? String.valueOf(((Supplier<?>) m).get()) : String.valueOf(m); }
	private static AssertionError err(Object m, String what) { String s = msg(m); return new AssertionError((s == null ? "" : s + " ==> ") + what); }

	public static void fail() { throw new AssertionError("fail"); }
	public static <V> V fail(String m) { throw new AssertionError(m); }
	public static <V> V fail(Supplier<String> m) { throw new AssertionError(m.get()); }
	public static <V> V fail(String m, Throwable cause) { throw new AssertionError(m, cause); }

	public static void assertTrue(boolean c) { assertTrue(c, (String) null); }
	public static void assertTrue(boolean c, String m) { if (!c) throw err(m, "expected: <true> but was: <false>"); }
	public static void assertTrue(boolean c, Supplier<String> m) { if (!c) throw err(m, "expected: <true> but was: <false>"); }
	public static void assertFalse(boolean c) { assertFalse(c, (String) null); }
	public static void assertFalse(boolean c, String m) { if (c) throw err(m, "expected: <false> but was: <true>"); }
	public static void assertFalse(boolean c, Supplier<String> m) { if (c) throw err(m, "expected: <false> but was: <true>"); }

	public static void assertNull(Object a) { assertNull(a, (String) null); }
	public static void assertNull(Object a, String m) { if (a != null) throw err(m, "expected: <null> but was: <" + a + ">"); }
	public static void assertNull(Object a, Supplier<String> m) { if (a != null) throw err(m, "expected: <null> but was: <" + a + ">"); }
	public static void assertNotNull(Object a) { assertNotNull(a, (String) null); }
	public static void assertNotNull(Object a, String m) { if (a == null) throw err(m, "expected: not <null>"); }
	public static void assertNotNull(Object a, Supplier<String> m) { if (a == null) throw err(m, "expected: not <null>"); }

	private static boolean eq(Object e, Object a) {
		if (e instanceof Double && a instanceof Double) return Double.doubleToLongBits((Double) e) == Double.doubleToLongBits((Double) a);
		if (e instanceof Float && a instanceof Float) return Float.floatToIntBits((Float) e) == Float.floatToIntBits((Float) a);
		return Objects.equals(e, a);
	}
	private static void eqOrFail(Object e, Object a, Object m) { if (!eq(e, a)) throw err(m, "expected: <" + e + "> but was: <" + a + ">"); }
	public static void assertEquals(Object e, Object a) { eqOrFail(e, a, null); }
	public static void assertEquals(Object e, Object a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Object e, Object a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(int e, int a) { eqOrFail(e, a, null); }
	public static void assertEquals(int e, int a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(int e, int a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(long e, long a) { eqOrFail(e, a, null); }
	public static void assertEquals(long e, long a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(long e, long a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(char e, char a) { eqOrFail(e, a, null); }
	public static void assertEquals(char e, char a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(byte e, byte a) { eqOrFail(e, a, null); }
	public static void assertEquals(short e, short a) { eqOrFail(e, a, null); }
	public static void assertEquals(boolean e, boolean a) { eqOrFail(e, a, null); }
	public static void assertEquals(boolean e, boolean a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(double e, double a) { eqOrFail(e, a, null); }
	public static void assertEquals(double e, double a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(double e, double a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(float e, float a) { eqOrFail(e, a, null); }
	public static void assertEquals(double e, double a, double d) { assertEquals(e, a, d, (String) null); }
	public static void assertEquals(double e, double a, double d, String m) {
		if (Double.doubleToLongBits(e) == Double.doubleToLongBits(a)) return;
		if (Math.abs(e - a) > d) throw err(m, "expected: <" + e + "> but was: <" + a + "> (delta " + d + ")");
	}
	public static void assertEquals(double e, double a, double d, Supplier<String> m) {
		if (Double.doubleToLongBits(e) == Double.doubleToLongBits(a)) return;
		if (Math.abs(e - a) > d) throw err(m, "expected: <" + e + "> but was: <" + a + "> (delta " + d + ")");
	}
	public static void assertEquals(float e, float a, float d) { if (Float.compare(e, a) != 0 && Math.abs(e - a) > d) throw err(null, e + " vs " + a); }

	public static void assertEquals(int e, Integer a) { eqOrFail(e, a, null); }
	public static void assertEquals(int e, Integer a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(int e, Integer a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Integer e, int a) { eqOrFail(e, a, null); }
	public static void assertEquals(Integer e, int a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Integer e, int a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Integer e, Integer a) { eqOrFail(e, a, null); }
	public static void assertEquals(Integer e, Integer a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Integer e, Integer a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(long e, Long a) { eqOrFail(e, a, null); }
	public static void assertEquals(long e, Long a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(long e, Long a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Long e, long a) { eqOrFail(e, a, null); }
	public static void assertEquals(Long e, long a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Long e, long a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Long e, Long a) { eqOrFail(e, a, null); }
	public static void assertEquals(Long e, Long a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Long e, Long a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(double e, Double a) { eqOrFail(e, a, null); }
	public static void assertEquals(double e, Double a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(double e, Double a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Double e, double a) { eqOrFail(e, a, null); }
	public static void assertEquals(Double e, double a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Double e, double a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Double e, Double a) { eqOrFail(e, a, null); }
	public static void assertEquals(Double e, Double a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Double e, Double a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(float e, Float a) { eqOrFail(e, a, null); }
	public static void assertEquals(float e, Float a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(float e, Float a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Float e, float a) { eqOrFail(e, a, null); }
	public static void assertEquals(Float e, float a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Float e, float a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Float e, Float a) { eqOrFail(e, a, null); }
	public static void assertEquals(Float e, Float a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Float e, Float a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(short e, Short a) { eqOrFail(e, a, null); }
	public static void assertEquals(short e, Short a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(short e, Short a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Short e, short a) { eqOrFail(e, a, null); }
	public static void assertEquals(Short e, short a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Short e, short a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Short e, Short a) { eqOrFail(e, a, null); }
	public static void assertEquals(Short e, Short a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Short e, Short a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(byte e, Byte a) { eqOrFail(e, a, null); }
	public static void assertEquals(byte e, Byte a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(byte e, Byte a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Byte e, byte a) { eqOrFail(e, a, null); }
	public static void assertEquals(Byte e, byte a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Byte e, byte a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Byte e, Byte a) { eqOrFail(e, a, null); }
	public static void assertEquals(Byte e, Byte a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Byte e, Byte a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(char e, Character a) { eqOrFail(e, a, null); }
	public static void assertEquals(char e, Character a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(char e, Character a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Character e, char a) { eqOrFail(e, a, null); }
	public static void assertEquals(Character e, char a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Character e, char a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertEquals(Character e, Character a) { eqOrFail(e, a, null); }
	public static void assertEquals(Character e, Character a, String m) { eqOrFail(e, a, m); }
	public static void assertEquals(Character e, Character a, Supplier<String> m) { eqOrFail(e, a, m); }
	public static void assertNotEquals(Object u, Object a) { assertNotEquals(u, a, (String) null); }
	public static void assertNotEquals(Object u, Object a, String m) { if (eq(u, a)) throw err(m, "expected: not equal but was: <" + a + ">"); }
	public static void assertNotEquals(Object u, Object a, Supplier<String> m) { if (eq(u, a)) throw err(m, "expected: not equal but was: <" + a + ">"); }
	public static void assertNotEquals(int u, int a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(int u, int a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(long u, long a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(long u, long a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(double u, double a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(double u, double a, String m) { assertNotEquals((Object) u, (Object) a, m); }

	public static void assertNotEquals(int u, Integer a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(int u, Integer a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Integer u, int a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Integer u, int a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Integer u, Integer a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Integer u, Integer a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(long u, Long a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(long u, Long a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Long u, long a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Long u, long a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Long u, Long a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Long u, Long a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(double u, Double a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(double u, Double a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Double u, double a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Double u, double a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertNotEquals(Double u, Double a) { assertNotEquals((Object) u, (Object) a); }
	public static void assertNotEquals(Double u, Double a, String m) { assertNotEquals((Object) u, (Object) a, m); }
	public static void assertSame(Object e, Object a) { assertSame(e, a, (String) null); }
	public static void assertSame(Object e, Object a, String m) { if (e != a) throw err(m, "expected same: <" + e + "> was not: <" + a + ">"); }
	public static void assertSame(Object e, Object a, Supplier<String> m) { if (e != a) throw err(m, "expected same: <" + e + "> was not: <" + a + ">"); }
	public static void assertNotSame(Object u, Object a) { if (u == a) throw err(null, "expected not same"); }
	public static void assertNotSame(Object u, Object a, String m) { if (u == a) throw err(m, "expected not same"); }

	public static void assertArrayEquals(int[] e, int[] a) { if (!Arrays.equals(e, a)) throw err(null, Arrays.toString(e) + " vs " + Arrays.toString(a)); }
	public static void assertArrayEquals(int[] e, int[] a, String m) { if (!Arrays.equals(e, a)) throw err(m, Arrays.toString(e) + " vs " + Arrays.toString(a)); }
	public static void assertArrayEquals(long[] e, long[] a) { if (!Arrays.equals(e, a)) throw err(null, Arrays.toString(e) + " vs " + Arrays.toString(a)); }
	public static void assertArrayEquals(byte[] e, byte[] a) { if (!Arrays.equals(e, a)) throw err(null, "byte arrays differ"); }
	public static void assertArrayEquals(byte[] e, byte[] a, String m) { if (!Arrays.equals(e, a)) throw err(m, "byte arrays differ"); }
	public static void assertArrayEquals(double[] e, double[] a) { if (!Arrays.equals(e, a)) throw err(null, Arrays.toString(e) + " vs " + Arrays.toString(a)); }
	public static void assertArrayEquals(Object[] e, Object[] a) { if (!Arrays.deepEquals(e, a)) throw err(null, Arrays.deepToString(e) + " vs " + Arrays.deepToString(a)); }
	public static void assertArrayEquals(Object[] e, Object[] a, String m) { if (!Arrays.deepEquals(e, a)) throw err(m, Arrays.deepToString(e) + " vs " + Arrays.deepToString(a)); }

	public static void assertIterableEquals(Iterable<?> e, Iterable<?> a) { assertIterableEquals(e, a, null); }
	public static void assertIterableEquals(Iterable<?> e, Iterable<?> a, String m) {
		Iterator<?> x = e.iterator(), y = a.iterator();
		while (x.hasNext() && y.hasNext()) if (!eq(x.next(), y.next())) throw err(m, "iterables differ: " + e + " vs " + a);
		if (x.hasNext() || y.hasNext()) throw err(m, "iterable lengths differ: " + e + " vs " + a);
	}

	public static <T extends Throwable> T assertThrows(Class<T> type, Executable e) { return assertThrows(type, e, (String) null); }
	public static <T extends Throwable> T assertThrows(Class<T> type, Executable e, Supplier<String> m) { return assertThrows(type, e, m == null ? null : m.get()); }
	public static <T extends Throwable> T assertThrows(Class<T> type, Executable e, String m) {
		try { e.execute(); } catch (Throwable t) {
			if (type.isInstance(t)) return type.cast(t);
			AssertionError a = err(m, "Unexpected exception type thrown, expected: <" + type.getName() + "> but was: <" + t.getClass().getName() + ">");
			a.initCause(t); throw a;
		}
		throw err(m, "Expected " + type.getName() + " to be thrown, but nothing was thrown.");
	}

	public static void assertDoesNotThrow(Executable e) { assertDoesNotThrow(e, (String) null); }
	public static void assertDoesNotThrow(Executable e, String m) {
		try { e.execute(); } catch (Throwable t) { AssertionError a = err(m, "Unexpected exception thrown: " + t); a.initCause(t); throw a; }
	}
	public static <T> T assertDoesNotThrow(ThrowingSupplier<T> s) {
		try { return s.get(); } catch (Throwable t) { AssertionError a = err(null, "Unexpected exception thrown: " + t); a.initCause(t); throw a; }
	}

	public static void assertAll(Executable... es) { assertAll((String) null, es); }
	public static void assertAll(String heading, Executable... es) {
		AssertionError first = null; int failures = 0;
		for (Executable e : es) try { e.execute(); } catch (Throwable t) { failures++; if (first == null) first = t instanceof AssertionError ? (AssertionError) t : new AssertionError(t); }
		if (first != null) { AssertionError a = new AssertionError((heading == null ? "" : heading + " ") + "(" + failures + " failure(s)) " + first.getMessage(), first); throw a; }
	}
	public static void assertAll(java.util.Collection<Executable> es) { assertAll(es.toArray(new Executable[0])); }
}
