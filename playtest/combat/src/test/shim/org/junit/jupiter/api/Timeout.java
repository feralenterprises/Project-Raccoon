package org.junit.jupiter.api;
/** Raccoon offline JUnit 5 shim: a per-test time limit (enforced by the runner). */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target({java.lang.annotation.ElementType.METHOD, java.lang.annotation.ElementType.TYPE})
public @interface Timeout { long value(); java.util.concurrent.TimeUnit unit() default java.util.concurrent.TimeUnit.SECONDS; }
