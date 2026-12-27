package io.github.adekbat307.rigcore.core;

import java.util.regex.Pattern;

public final class CommandSanitizer {

    private static final int MAX_PATH_LENGTH = 512;
    private static final int MAX_PACKAGE_LENGTH = 255;

    private static final Pattern SYSFS_PATH_PATTERN = Pattern.compile(
            "^(?:/sys/|/proc/|/data/adb/)[A-Za-z0-9._/@:+-]+$");

    private static final Pattern GOVERNOR_PATTERN = Pattern.compile(
            "^[A-Za-z0-9][A-Za-z0-9_-]{0,31}$");

    private static final Pattern ZRAM_ALGO_PATTERN = Pattern.compile(
            "^[a-z0-9][a-z0-9_-]{0,31}$");

    private static final Pattern PACKAGE_NAME_PATTERN = Pattern.compile(
            "^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+$");

    private CommandSanitizer() {
    }

    public static boolean isValidSysfsPath(String path) {
        if (path == null || path.isEmpty() || path.length() > MAX_PATH_LENGTH) {
            return false;
        }
        if (path.contains("..") || path.contains("//")) {
            return false;
        }
        return SYSFS_PATH_PATTERN.matcher(path).matches();
    }

    public static boolean isValidGovernor(String gov) {
        if (gov == null || gov.isEmpty()) {
            return false;
        }
        return GOVERNOR_PATTERN.matcher(gov).matches();
    }

    public static boolean isValidZramAlgo(String alg) {
        if (alg == null || alg.isEmpty()) {
            return false;
        }
        return ZRAM_ALGO_PATTERN.matcher(alg).matches();
    }

    public static boolean isValidPackageName(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.length() > MAX_PACKAGE_LENGTH) {
            return false;
        }
        return PACKAGE_NAME_PATTERN.matcher(pkg).matches();
    }

    public static long requireLongInRange(long value, long min, long max) {
        if (min > max) {
            throw new IllegalArgumentException("Invalid range: min=" + min + " > max=" + max);
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    "Value " + value + " out of range [" + min + ", " + max + "]");
        }
        return value;
    }
}
