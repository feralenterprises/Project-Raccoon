package org.junit.jupiter.api;
/** Raccoon offline JUnit 5 shim (subset used by the ported Burrow tests). */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target({java.lang.annotation.ElementType.METHOD, java.lang.annotation.ElementType.TYPE})
public @interface BeforeEach { String value() default ""; }
