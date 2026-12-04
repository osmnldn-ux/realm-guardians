// Tiny reflective runner for the JUnit shim: runs every @Test in the given classes.
import java.lang.reflect.InvocationTargetException

fun main(args: Array<String>) {
    var passed = 0
    val failures = ArrayList<String>()
    for (name in args) {
        val cls = Class.forName(name)
        for (m in cls.declaredMethods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.sortedBy { it.name }) {
            try {
                m.invoke(cls.getDeclaredConstructor().newInstance()); passed++
                println("  PASS ${cls.simpleName}.${m.name}")
            } catch (e: InvocationTargetException) {
                failures += "${cls.simpleName}.${m.name}: ${e.targetException}"
                println("  FAIL ${cls.simpleName}.${m.name}: ${e.targetException}")
            }
        }
    }
    println("Tests: $passed passed, ${failures.size} failed")
    if (failures.isNotEmpty()) kotlin.system.exitProcess(1)
}
