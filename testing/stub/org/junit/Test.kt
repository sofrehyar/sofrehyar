package org.junit

/**
 * Local stand-in for JUnit 4's @Test so the same test sources compile in this sandbox,
 * where Maven repositories are unreachable. Under Gradle the real junit:junit is used and
 * this directory is not on the classpath.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Test
