package io.github.adekbat307.rigcore.overlay;

import io.github.adekbat307.rigcore.hardware.HardwareModels;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class HudLayoutMathTest {

    private HudLayoutMathTest() {
    }

    public static void testClampPositionOnRotationAndNegativeBounds() {
        int[] clamped = HudLayoutMath.clampPosition(-200, 2400, 260, 90, 2712, 1220, 48);
        assertEquals(0, clamped[0]);
        assertEquals(1220 - 90, clamped[1]);

        int[] topClamped = HudLayoutMath.clampPosition(3000, 10, 260, 90, 1220, 2712, 120);
        assertEquals(1220 - 260, topClamped[0]);
        assertEquals(120, topClamped[1]);
    }

    public static void testFormatsCompactAndTwoLineMetrics() {
        HardwareModels.TelemetrySnapshot snap = new HardwareModels.TelemetrySnapshot(
                1000L, true,
                new HardwareModels.FpsReading(120, 120, "game", "FPSGO"),
                new HardwareModels.BatteryThermalStatus(50, false, 41.2f, -4.6f, -1200, 3.85f, 64.0f, 52.0f),
                45, 3100, 900, 62, 120, 11468L, 4800L, ""
        );
        HudLayoutMath.HudMetricMask defaultMask = new HudLayoutMath.HudMetricMask(
                true, true, false, false, false, false, false, false
        );
        assertEquals("120 FPS · 41.2°C", HudLayoutMath.formatCompactLine(snap, defaultMask));

        HardwareModels.TelemetrySnapshot noFps = new HardwareModels.TelemetrySnapshot(
                1000L, false,
                new HardwareModels.FpsReading(0, 60, "", "SDK"),
                new HardwareModels.BatteryThermalStatus(50, false, 41.2f, 0f, 0, 3.85f, 0f, 0f),
                0, 0, 0, 0, 60, 11468L, 4800L, ""
        );
        assertEquals("— FPS · 41.2°C", HudLayoutMath.formatCompactLine(noFps, defaultMask));

        HudLayoutMath.HudMetricMask fullMask = new HudLayoutMath.HudMetricMask(
                true, true, true, true, true, true, true, true
        );
        String line2 = HudLayoutMath.formatDetailLine(snap, fullMask);
        assertTrue(line2.contains("SoC 64°C"));
        assertTrue(line2.contains("-4.6W"));
        assertTrue(line2.contains("120Hz"));

        HudLayoutMath.HudMetricMask extendedMask = new HudLayoutMath.HudMetricMask(
                true, true, false, false, false, false, false, false,
                true, true, true
        );
        String compactExt = HudLayoutMath.formatCompactLine(snap, extendedMask);
        assertTrue(compactExt.contains("CPU 45%"));
        assertTrue(compactExt.contains("GPU 62%"));
        assertTrue(compactExt.contains("-1200mA"));

        String detailExt = HudLayoutMath.formatDetailLine(snap, extendedMask);
        assertTrue(detailExt.contains("CPU 45%"));
        assertTrue(detailExt.contains("GPU 62%"));
        assertTrue(detailExt.contains("-1200mA"));
    }

    public static void testFpsRingBufferHandlesWrapAroundAndStats() {
        HudLayoutMath.FpsRingBuffer buf = new HudLayoutMath.FpsRingBuffer(60);
        assertEquals(0, buf.min());
        assertEquals(0, buf.avg());

        for (int i = 1; i <= 75; i++) {
            buf.push(i <= 15 ? 30 : 60 + (i % 60));
        }
        int[] snap = buf.snapshot();
        assertEquals(60, snap.length);
        // Old 30s (indices 1..15) were evicted; remaining values are 60..119
        assertEquals(60, buf.min());
        assertTrue(buf.avg() >= 88 && buf.avg() <= 91);
    }
}
