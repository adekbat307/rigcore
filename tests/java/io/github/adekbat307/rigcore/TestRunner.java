package io.github.adekbat307.rigcore;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class TestRunner {

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private TestRunner() {
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("Usage: TestRunner <test-class-fqcn> [...]");
            System.exit(1);
        }

        int total = 0;
        int passed = 0;
        int failed = 0;

        for (String className : args) {
            Class<?> clazz;
            try {
                clazz = Class.forName(className);
            } catch (Throwable t) {
                total++;
                failed++;
                System.out.println("FAIL: " + className + " -> unable to load class: " + t);
                t.printStackTrace(System.out);
                continue;
            }

            List<Method> testMethods = new ArrayList<>();
            for (Method method : clazz.getDeclaredMethods()) {
                int mods = method.getModifiers();
                if (Modifier.isPublic(mods)
                        && Modifier.isStatic(mods)
                        && method.getReturnType() == Void.TYPE
                        && method.getParameterCount() == 0
                        && method.getName().startsWith("test")) {
                    testMethods.add(method);
                }
            }
            testMethods.sort(Comparator.comparing(Method::getName));

            if (testMethods.isEmpty()) {
                total++;
                failed++;
                System.out.println("FAIL: " + className + " -> no public static void test*() methods found");
                continue;
            }

            for (Method method : testMethods) {
                total++;
                String label = className + "#" + method.getName();
                try {
                    method.invoke(null);
                    passed++;
                    System.out.println("PASS: " + label);
                } catch (InvocationTargetException ite) {
                    failed++;
                    Throwable cause = ite.getCause() != null ? ite.getCause() : ite;
                    System.out.println("FAIL: " + label + " -> " + cause.getMessage());
                    if (!(cause instanceof AssertionError)) {
                        cause.printStackTrace(System.out);
                    }
                } catch (Throwable t) {
                    failed++;
                    System.out.println("FAIL: " + label + " -> " + t);
                    t.printStackTrace(System.out);
                }
            }
        }

        System.out.println("Summary: " + passed + "/" + total + " passing (" + failed + " failed)");
        if (total == 0 || failed > 0) {
            System.exit(1);
        }
    }

    public static void assertTrue(boolean condition) {
        assertTrue(condition, "Expected true but was false");
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertFalse(boolean condition) {
        assertFalse(condition, "Expected false but was true");
    }

    public static void assertFalse(boolean condition, String message) {
        if (condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertEquals(Object expected, Object actual) {
        assertEquals(expected, actual, "Expected <" + expected + "> but was <" + actual + ">");
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    public static void assertEquals(long expected, long actual) {
        assertEquals(expected, actual, "Expected <" + expected + "> but was <" + actual + ">");
    }

    public static void assertEquals(long expected, long actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    public static void assertEquals(int expected, int actual) {
        assertEquals((long) expected, (long) actual);
    }

    public static void assertEquals(int expected, int actual, String message) {
        assertEquals((long) expected, (long) actual, message);
    }

    public static void assertEquals(double expected, double actual, double delta) {
        assertEquals(expected, actual, delta,
                "Expected <" + expected + "> +/- <" + delta + "> but was <" + actual + ">");
    }

    public static void assertEquals(double expected, double actual, double delta, String message) {
        if (Double.isNaN(expected) || Double.isNaN(actual) || Math.abs(expected - actual) > delta) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ", delta=" + delta + ")");
        }
    }

    public static void assertNotNull(Object value) {
        assertNotNull(value, "Expected non-null value");
    }

    public static void assertNotNull(Object value, String message) {
        if (value == null) {
            throw new AssertionError(message);
        }
    }

    public static void assertNull(Object value) {
        assertNull(value, "Expected null but was <" + value + ">");
    }

    public static void assertNull(Object value, String message) {
        if (value != null) {
            throw new AssertionError(message);
        }
    }

    public static <T extends Throwable> T assertThrows(Class<T> expectedType, ThrowingRunnable action) {
        return assertThrows(expectedType, action,
                "Expected exception " + expectedType.getName() + " to be thrown");
    }

    public static <T extends Throwable> T assertThrows(Class<T> expectedType, ThrowingRunnable action, String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expectedType.isInstance(t)) {
                return expectedType.cast(t);
            }
            throw new AssertionError(message + " (but threw " + t.getClass().getName() + ": " + t.getMessage() + ")", t);
        }
        throw new AssertionError(message + " (nothing was thrown)");
    }
}
