package io.github.adekbat307.rigcore.core;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class RootShellTest {

    private RootShellTest() {
    }

    public static void testExecCapturesStdoutStderrAndExitCode() {
        RootShell shell = new RootShell(new String[]{"sh"}, false);
        try {
            assertTrue(shell.isRootAvailable());
            ShellExecutor.ExecResult ok = shell.exec("echo hello_em2; echo warn_em2 >&2", 3000L);
            assertTrue(ok.isSuccess());
            assertFalse(ok.timedOut());
            assertEquals(0, ok.exitCode());
            assertEquals("hello_em2", ok.stdout());
            assertEquals("warn_em2", ok.stderr());

            ShellExecutor.ExecResult fail = shell.exec("echo partial; (exit 42)", 3000L);
            assertFalse(fail.isSuccess());
            assertFalse(fail.timedOut());
            assertEquals(42, fail.exitCode());
            assertEquals("partial", fail.stdout());

            ShellExecutor.ExecResult noNewline = shell.exec("printf 'no_nl'", 3000L);
            assertTrue(noNewline.isSuccess());
            assertEquals("no_nl", noNewline.stdout());
        } finally {
            shell.close();
        }
    }

    public static void testTimeoutKillsAndRecoversSession() {
        RootShell shell = new RootShell(new String[]{"sh"}, false);
        try {
            long start = System.currentTimeMillis();
            ShellExecutor.ExecResult timedOut = shell.exec("echo before; sleep 10", 250L);
            long elapsedMs = System.currentTimeMillis() - start;
            assertTrue(timedOut.timedOut());
            assertFalse(timedOut.isSuccess());
            assertEquals(-1, timedOut.exitCode());
            assertTrue(elapsedMs < 1800L);

            ShellExecutor.ExecResult after = shell.exec("echo recovered", 3000L);
            assertTrue(after.isSuccess());
            assertEquals("recovered", after.stdout());
        } finally {
            shell.close();
        }
    }

    public static void testUnavailableBinaryCachesFalseUntilRecheck() {
        RootShell shell = new RootShell(new String[]{"/nonexistent/rigcore_missing_su"}, true);
        assertFalse(shell.peekRootAvailable());
        assertFalse(shell.isRootAvailable());
        ShellExecutor.ExecResult res = shell.exec("id", 1000L);
        assertFalse(res.isSuccess());
        assertFalse(res.timedOut());
        assertFalse(shell.recheckRoot());
    }

    public static void testPeekRootDoesNotSpawnShellBeforeProbe() {
        RootShell shell = new RootShell(new String[]{"sh"}, false);
        try {
            long start = System.currentTimeMillis();
            assertFalse(shell.peekRootAvailable());
            assertTrue(System.currentTimeMillis() - start < 100L);
            assertTrue(shell.recheckRoot());
            assertTrue(shell.peekRootAvailable());
        } finally {
            shell.close();
        }
    }

    public static void testConsecutiveEofFailuresInvalidateRootCache() {
        // Simulates a binary that immediately exits without running commands (e.g., revoked temp root)
        RootShell shell = new RootShell(new String[]{"true"}, false);
        try {
            assertFalse(shell.recheckRoot());
            assertFalse(shell.peekRootAvailable());
        } finally {
            shell.close();
        }
    }
}
