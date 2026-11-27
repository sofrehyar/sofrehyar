import java.io.File
import java.lang.reflect.InvocationTargetException

/** Minimal JUnit-4-style runner: finds classes with org.junit.Test methods and runs them. */
fun main(args: Array<String>) {
    val root = File(args[0])
    val classNames = root.walkTopDown()
        .filter { it.isFile && it.name.endsWith(".class") && !it.name.contains('$') }
        .map { it.relativeTo(root).path.removeSuffix(".class").replace(File.separatorChar, '.') }
        .sorted().toList()
    var passed = 0
    val failures = mutableListOf<String>()
    for (name in classNames) {
        val cls = Class.forName(name)
        val tests = cls.declaredMethods.filter { m -> m.annotations.any { it.annotationClass.qualifiedName == "org.junit.Test" } }
        if (tests.isEmpty()) continue
        for (m in tests.sortedBy { it.name }) {
            if (m.returnType != Void.TYPE) {
                failures += "${cls.simpleName}.${m.name}: test method must return void (JUnit rejects it)"; continue
            }
            val instance = cls.getDeclaredConstructor().newInstance()
            try {
                m.invoke(instance); passed++
            } catch (e: InvocationTargetException) {
                failures += "${cls.simpleName}.${m.name}: ${e.targetException}"
            }
        }
    }
    println("PASSED: $passed  FAILED: ${failures.size}")
    failures.forEach { println("  FAIL $it") }
    if (failures.isNotEmpty()) kotlin.system.exitProcess(1)
}
