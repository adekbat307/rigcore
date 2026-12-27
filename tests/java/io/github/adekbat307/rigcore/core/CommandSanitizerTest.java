package io.github.adekbat307.rigcore.core;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertThrows;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class CommandSanitizerTest {

    private CommandSanitizerTest() {
    }

    public static void testValidatesSysfsAndRejectsInjection() {
        assertTrue(CommandSanitizer.isValidSysfsPath("/sys/devices/system/cpu/cpufreq/policy0/scaling_max_freq"));
        assertTrue(CommandSanitizer.isValidSysfsPath("/proc/gpufreqv2/fix_target_opp_index"));
        assertTrue(CommandSanitizer.isValidSysfsPath("/data/adb/modules/extreme/config.prop"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/block/zram0/disksize; rm -rf /"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/../etc/passwd"));
        assertTrue(CommandSanitizer.isValidGovernor("sugov_ext"));
        assertFalse(CommandSanitizer.isValidGovernor("schedutil && id"));
        assertTrue(CommandSanitizer.isValidZramAlgo("lzo-rle"));
        assertFalse(CommandSanitizer.isValidZramAlgo("lz4\nid"));
        assertTrue(CommandSanitizer.isValidPackageName("com.tencent.ig"));
        assertFalse(CommandSanitizer.isValidPackageName("com.bad;reboot"));
        assertEquals(120L, CommandSanitizer.requireLongInRange(120L, 30L, 144L));
    }

    public static void testRejectsNullEmptyAndMetaCharactersInSysfsPath() {
        assertFalse(CommandSanitizer.isValidSysfsPath(null));
        assertFalse(CommandSanitizer.isValidSysfsPath(""));
        assertFalse(CommandSanitizer.isValidSysfsPath("/etc/passwd"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/class/../../etc/shadow"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/cpu|cat"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/cpu&bg"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/$HOME"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/`id`"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/a<b>c"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/(sub)"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/a\nb"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/a\rb"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/a'b"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/a\"b"));
        assertFalse(CommandSanitizer.isValidSysfsPath("/sys/devices/with space"));
    }

    public static void testValidatesGovernorsAndZramAlgos() {
        assertTrue(CommandSanitizer.isValidGovernor("schedutil"));
        assertTrue(CommandSanitizer.isValidGovernor("performance"));
        assertTrue(CommandSanitizer.isValidGovernor("uclamp-0"));
        assertFalse(CommandSanitizer.isValidGovernor(null));
        assertFalse(CommandSanitizer.isValidGovernor(""));
        assertFalse(CommandSanitizer.isValidGovernor("schedutil;id"));
        assertFalse(CommandSanitizer.isValidGovernor("sched util"));
        assertFalse(CommandSanitizer.isValidGovernor("schedutil\n"));

        assertTrue(CommandSanitizer.isValidZramAlgo("lz4"));
        assertTrue(CommandSanitizer.isValidZramAlgo("zstd"));
        assertTrue(CommandSanitizer.isValidZramAlgo("lz4hc"));
        assertFalse(CommandSanitizer.isValidZramAlgo(null));
        assertFalse(CommandSanitizer.isValidZramAlgo(""));
        assertFalse(CommandSanitizer.isValidZramAlgo("lz4|id"));
        assertFalse(CommandSanitizer.isValidZramAlgo("lz4\rid"));
        assertFalse(CommandSanitizer.isValidZramAlgo("lz4 extra"));
    }

    public static void testValidatesPackageNames() {
        assertTrue(CommandSanitizer.isValidPackageName("io.github.adekbat307.rigcore"));
        assertTrue(CommandSanitizer.isValidPackageName("com.miHoYo.GenshinImpact"));
        assertTrue(CommandSanitizer.isValidPackageName("org.example_app.v2"));
        assertFalse(CommandSanitizer.isValidPackageName(null));
        assertFalse(CommandSanitizer.isValidPackageName(""));
        assertFalse(CommandSanitizer.isValidPackageName("single"));
        assertFalse(CommandSanitizer.isValidPackageName(".com.example"));
        assertFalse(CommandSanitizer.isValidPackageName("com.example."));
        assertFalse(CommandSanitizer.isValidPackageName("com..example"));
        assertFalse(CommandSanitizer.isValidPackageName("1com.example"));
        assertFalse(CommandSanitizer.isValidPackageName("com.example-app"));
        assertFalse(CommandSanitizer.isValidPackageName("com.example$(id)"));
    }

    public static void testRequireLongInRangeEnforcesBounds() {
        assertEquals(30L, CommandSanitizer.requireLongInRange(30L, 30L, 144L));
        assertEquals(144L, CommandSanitizer.requireLongInRange(144L, 30L, 144L));
        assertThrows(IllegalArgumentException.class,
                () -> CommandSanitizer.requireLongInRange(29L, 30L, 144L));
        assertThrows(IllegalArgumentException.class,
                () -> CommandSanitizer.requireLongInRange(145L, 30L, 144L));
        assertThrows(IllegalArgumentException.class,
                () -> CommandSanitizer.requireLongInRange(Long.MIN_VALUE, 0L, 100L));
        assertThrows(IllegalArgumentException.class,
                () -> CommandSanitizer.requireLongInRange(10L, 20L, 10L));
    }
}
