package io.github.adekbat307.rigcore.island;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class HyperIslandCoexistenceTest {

    private static final String DUMPSYS_HIDDEN =
            "  Window #5 Window{15ac69b u0 DynamicIslandWindow}:\n"
            + "    mOwnerUid=1000 showForAllUsers=true package=miui.systemui.plugin appop=NONE\n"
            + "    mViewVisibility=0x4 mHaveFrame=true mObscured=false\n"
            + "    mHasSurface=false isReadyForDisplay()=false\n"
            + "    Frames: parent=[0,0][1220,2712] display=[0,0][1220,2712] frame=[0,0][1220,0]\n"
            + "    isOnScreen=false\n"
            + "    isVisible=false\n";

    private static final String DUMPSYS_ACTIVE =
            "  Window #5 Window{15ac69b u0 DynamicIslandWindow}:\n"
            + "    mOwnerUid=1000 showForAllUsers=true package=miui.systemui.plugin appop=NONE\n"
            + "    mViewVisibility=0x0 mHaveFrame=true mObscured=false\n"
            + "    mHasSurface=true isReadyForDisplay()=true\n"
            + "    Frames: parent=[0,0][1220,2712] display=[0,0][1220,2712] frame=[0,0][1220,138]\n"
            + "    isOnScreen=true\n"
            + "    isVisible=true\n";

    private HyperIslandCoexistenceTest() {
    }

    public static void testParsesDynamicIslandWindowActiveAndHidden() {
        assertFalse(HyperIslandCoexistenceController.parseDynamicIslandWindowActive(DUMPSYS_HIDDEN));
        assertTrue(HyperIslandCoexistenceController.parseDynamicIslandWindowActive(DUMPSYS_ACTIVE));
        assertFalse(HyperIslandCoexistenceController.parseDynamicIslandWindowActive(""));
        assertFalse(HyperIslandCoexistenceController.parseDynamicIslandWindowActive("random unrelated text"));
    }

    public static void testDetectsAndDeduplicatesMiuiFocusNotifications() {
        assertTrue(HyperIslandCoexistenceController.isHyperOsFocusNotification(
                new HashSet<>(Arrays.asList("android.title", "miui.focus.param"))
        ));
        assertTrue(HyperIslandCoexistenceController.isHyperOsFocusNotification(
                new HashSet<>(Collections.singletonList("miui.focus.ticker"))
        ));
        assertFalse(HyperIslandCoexistenceController.isHyperOsFocusNotification(
                new HashSet<>(Arrays.asList("android.title", "android.text"))
        ));

        HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();
        IslandModels.NotifInfo focusNotif = new IslandModels.NotifInfo(
                "k1", "com.miui.clock", "Таймер", "04:59", true, 1000L, 4500L
        );
        IslandModels.IslandInput input = new IslandModels.IslandInput(
                null, focusNotif, null, null, false
        );

        IslandModels.IslandRenderState autoYield = fsm.computeEffectiveState(input, IslandModels.HyperMode.AUTO_YIELD, 1200L);
        assertFalse(autoYield.visible);

        IslandModels.IslandRenderState suppress = fsm.computeEffectiveState(input, IslandModels.HyperMode.SUPPRESS_HYPER, 1200L);
        assertTrue(suppress.visible, "SUPPRESS_HYPER must display HyperOS focus notifications");
        assertEquals(IslandModels.IslandSlot.NOTIFICATION, suppress.primarySlot);

        IslandModels.IslandRenderState alwaysOn = fsm.computeEffectiveState(input, IslandModels.HyperMode.ALWAYS_ON, 1200L);
        assertTrue(alwaysOn.visible);
        assertEquals(IslandModels.IslandSlot.NOTIFICATION, alwaysOn.primarySlot);
    }

    public static void testApplies450msDebounceAfterHyperIslandDisappears() {
        HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();
        assertFalse(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 1000L));

        fsm.updateHyperIslandWindow(true, 1000L);
        assertTrue(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 1000L));
        assertFalse(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.SUPPRESS_HYPER, 1000L),
                "SUPPRESS_HYPER must not yield to DynamicIslandWindow");
        assertFalse(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.ALWAYS_ON, 1000L));

        fsm.updateHyperIslandWindow(false, 2000L);
        assertTrue(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 2300L));
        assertTrue(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 2449L));
        assertFalse(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 2451L));

        // Re-activation resets debounce cleanly
        fsm.updateHyperIslandWindow(true, 2500L);
        assertTrue(fsm.shouldYieldToHyperIsland(IslandModels.HyperMode.AUTO_YIELD, 2500L));
    }

    public static void testLockscreenPrivacyShadeAndLandscapePolicies() {
        HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();
        IslandModels.NotifInfo notif = new IslandModels.NotifInfo(
                "k2", "org.telegram.messenger", "Алексей", "Секретный код 1234", false, 1000L, 4500L
        );
        IslandModels.MediaInfo media = new IslandModels.MediaInfo(
                "com.spotify.music", "Midnight City", "M83", true
        );
        IslandModels.IslandInput both = new IslandModels.IslandInput(media, notif, null, null, false);

        // Lockscreen with hideOnLockscreen=false: hides private notification, keeps media
        fsm.updateEnvironment(true, true, false, false, false, true);
        IslandModels.IslandRenderState lockState = fsm.computeEffectiveState(both, IslandModels.HyperMode.AUTO_YIELD, 1200L);
        assertTrue(lockState.visible);
        assertEquals(IslandModels.IslandSlot.MEDIA, lockState.primarySlot);
        assertNull(lockState.notif);

        // Lockscreen with hideOnLockscreen=true: hides everything
        fsm.updateEnvironment(true, true, false, false, true, true);
        assertFalse(fsm.computeEffectiveState(both, IslandModels.HyperMode.AUTO_YIELD, 1200L).visible);

        // Notification shade expanded: always hides
        fsm.updateEnvironment(true, false, true, false, false, true);
        assertFalse(fsm.computeEffectiveState(both, IslandModels.HyperMode.AUTO_YIELD, 1200L).visible);

        // Landscape with hideInLandscape=true: hides
        fsm.updateEnvironment(true, false, false, true, false, true);
        assertFalse(fsm.computeEffectiveState(both, IslandModels.HyperMode.AUTO_YIELD, 1200L).visible);
    }

    public static void testSlotPriorityAndDualMediaTimerPill() {
        HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();
        IslandModels.MediaInfo media = new IslandModels.MediaInfo("com.music", "Track", "Artist", true);
        IslandModels.TimerState timer = new IslandModels.TimerState(true, false, 125L, "02:05");
        IslandModels.ChargingBtInfo chg = new IslandModels.ChargingBtInfo("Зарядка", "+28.8 W · 24%", 1000L, 4000L);

        // Media + Timer active -> dual pill
        IslandModels.IslandRenderState dual = fsm.computeEffectiveState(
                new IslandModels.IslandInput(media, null, timer, null, false),
                IslandModels.HyperMode.AUTO_YIELD,
                1500L
        );
        assertTrue(dual.visible);
        assertEquals(IslandModels.IslandSlot.MEDIA, dual.primarySlot);
        assertTrue(dual.dualTimerBadge);

        // Charging beats Media+Timer temporarily until expired
        IslandModels.IslandRenderState chgState = fsm.computeEffectiveState(
                new IslandModels.IslandInput(media, null, timer, chg, false),
                IslandModels.HyperMode.AUTO_YIELD,
                2000L
        );
        assertEquals(IslandModels.IslandSlot.CHARGING_BT, chgState.primarySlot);

        // Idle hidden by default unless showIdle=true
        IslandModels.IslandRenderState idleOff = fsm.computeEffectiveState(
                new IslandModels.IslandInput(null, null, null, null, false),
                IslandModels.HyperMode.AUTO_YIELD,
                5000L
        );
        assertFalse(idleOff.visible);

        IslandModels.IslandRenderState idleOn = fsm.computeEffectiveState(
                new IslandModels.IslandInput(null, null, null, null, true),
                IslandModels.HyperMode.AUTO_YIELD,
                5000L
        );
        assertTrue(idleOn.visible);
        assertEquals(IslandModels.IslandSlot.IDLE, idleOn.primarySlot);

        // hasPendingContent differentiates waiting media from empty idle during yield
        assertTrue(fsm.hasPendingContent(new IslandModels.IslandInput(media, null, null, null, false), IslandModels.HyperMode.AUTO_YIELD, 5000L));
        assertFalse(fsm.hasPendingContent(new IslandModels.IslandInput(null, null, null, null, false), IslandModels.HyperMode.AUTO_YIELD, 5000L));
    }
}
