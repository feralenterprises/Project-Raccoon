package org.junit.jupiter.api.function;
/** Raccoon offline JUnit 5 shim. */
@FunctionalInterface
public interface ThrowingSupplier<T> { T get() throws Throwable; }
