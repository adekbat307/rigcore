package com.mtkai.nativeui.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class RootShell implements ShellExecutor {

    private static final String[] SU_CANDIDATES = {
            "su",
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su"
    };

    private static final long ROOT_PROBE_TIMEOUT_MS = 2500L;
    private static final RootShell INSTANCE = new RootShell();

    private final Object execLock = new Object();
    private final AtomicLong commandSeq = new AtomicLong(0L);
    private final String[] shellCandidates;
    private final boolean requireUidZero;
    private final ExecutorService readerPool;

    private volatile Boolean rootAvailableCache;
    private Process process;
    private BufferedWriter stdin;
    private BufferedReader stdout;
    private BufferedReader stderr;

    private RootShell() {
        this(SU_CANDIDATES, true);
    }

    RootShell(String[] shellCandidates, boolean requireUidZero) {
        this.shellCandidates = shellCandidates.clone();
        this.requireUidZero = requireUidZero;
        AtomicInteger threadSeq = new AtomicInteger(0);
        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "em2-shell-io-" + threadSeq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        this.readerPool = Executors.newCachedThreadPool(factory);
    }

    public static RootShell getInstance() {
        return INSTANCE;
    }

    @Override
    public boolean isRootAvailable() {
        Boolean cached = rootAvailableCache;
        if (cached != null) {
            return cached;
        }
        return recheckRoot();
    }

    @Override
    public boolean recheckRoot() {
        synchronized (execLock) {
            destroyProcessLocked();
            rootAvailableCache = null;
            ExecResult probe = execInternalLocked("id", ROOT_PROBE_TIMEOUT_MS);
            boolean available = probe.isSuccess()
                    && (!requireUidZero || probe.stdout.contains("uid=0"));
            if (!available) {
                destroyProcessLocked();
            }
            rootAvailableCache = available;
            return available;
        }
    }

    @Override
    public ExecResult exec(String command, long timeoutMs) {
        if (command == null || command.trim().isEmpty()) {
            return new ExecResult(0, "", "", false);
        }
        long effectiveTimeout = timeoutMs > 0L ? timeoutMs : DEFAULT_TIMEOUT_MS;
        synchronized (execLock) {
            if (Boolean.FALSE.equals(rootAvailableCache)) {
                return new ExecResult(-1, "", "Root unavailable", false);
            }
            ExecResult result = execInternalLocked(command, effectiveTimeout);
            if (Boolean.FALSE.equals(rootAvailableCache)) {
                return result;
            }
            return result;
        }
    }

    public void close() {
        synchronized (execLock) {
            destroyProcessLocked();
        }
    }

    private ExecResult execInternalLocked(String command, long timeoutMs) {
        if (!ensureSessionLocked()) {
            rootAvailableCache = false;
            return new ExecResult(-1, "", "Unable to start shell process", false);
        }

        long id = commandSeq.incrementAndGet();
        String outMarker = "__EM2_DONE_" + id + "__:";
        String errMarker = "__EM2_ERR_DONE_" + id + "__";

        StringBuilder payload = new StringBuilder(command.length() + 128);
        payload.append(command);
        if (!command.endsWith("\n")) {
            payload.append('\n');
        }
        payload.append("__em2_rc=$?\n");
        payload.append("printf '%s%d\\n' '").append(outMarker).append("' \"$__em2_rc\"\n");
        payload.append("printf '%s\\n' '").append(errMarker).append("' >&2\n");

        try {
            stdin.write(payload.toString());
            stdin.flush();
        } catch (IOException writeErr) {
            destroyProcessLocked();
            if (!ensureSessionLocked()) {
                return new ExecResult(-1, "", "Shell write failed: " + writeErr.getMessage(), false);
            }
            try {
                stdin.write(payload.toString());
                stdin.flush();
            } catch (IOException retryErr) {
                destroyProcessLocked();
                return new ExecResult(-1, "", "Shell write retry failed: " + retryErr.getMessage(), false);
            }
        }

        StringBuffer outBuf = new StringBuffer();
        StringBuffer errBuf = new StringBuffer();
        BufferedReader outReader = stdout;
        BufferedReader errReader = stderr;

        Future<MarkerOutcome> outFuture = readerPool.submit(() -> readUntilMarker(outReader, outMarker, outBuf, true));
        Future<MarkerOutcome> errFuture = readerPool.submit(() -> readUntilMarker(errReader, errMarker, errBuf, false));

        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        try {
            MarkerOutcome outOutcome = outFuture.get(remainingMillis(deadlineNanos), TimeUnit.MILLISECONDS);
            MarkerOutcome errOutcome = errFuture.get(remainingMillis(deadlineNanos), TimeUnit.MILLISECONDS);

            if (!outOutcome.sawMarker || !errOutcome.sawMarker) {
                destroyProcessLocked();
                int fallbackExit = outOutcome.sawMarker ? outOutcome.exitCode : -1;
                return new ExecResult(fallbackExit, outBuf.toString(), errBuf.toString(), false);
            }
            return new ExecResult(outOutcome.exitCode, outBuf.toString(), errBuf.toString(), false);
        } catch (TimeoutException te) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            return new ExecResult(-1, outBuf.toString(), errBuf.toString(), true);
        } catch (InterruptedException ie) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            Thread.currentThread().interrupt();
            return new ExecResult(-1, outBuf.toString(), "Interrupted", false);
        } catch (ExecutionException ee) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
            return new ExecResult(-1, outBuf.toString(), "Shell read failed: " + cause.getMessage(), false);
        }
    }

    private static long remainingMillis(long deadlineNanos) {
        long remaining = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
        return Math.max(1L, remaining);
    }

    private static MarkerOutcome readUntilMarker(
            BufferedReader reader,
            String marker,
            StringBuffer target,
            boolean parseExitCode) throws IOException {
        boolean firstLine = true;
        String line;
        while ((line = reader.readLine()) != null) {
            int idx = line.indexOf(marker);
            if (idx >= 0) {
                if (idx > 0) {
                    if (!firstLine) {
                        target.append('\n');
                    }
                    target.append(line, 0, idx);
                }
                int exitCode = 0;
                if (parseExitCode) {
                    String rawCode = line.substring(idx + marker.length()).trim();
                    try {
                        exitCode = Integer.parseInt(rawCode);
                    } catch (NumberFormatException ignored) {
                        exitCode = -1;
                    }
                }
                return new MarkerOutcome(true, exitCode);
            }
            if (!firstLine) {
                target.append('\n');
            }
            target.append(line);
            firstLine = false;
        }
        return new MarkerOutcome(false, -1);
    }

    private boolean ensureSessionLocked() {
        if (process != null && process.isAlive() && stdin != null && stdout != null && stderr != null) {
            return true;
        }
        destroyProcessLocked();
        for (String candidate : shellCandidates) {
            try {
                Process started = new ProcessBuilder(candidate).start();
                process = started;
                stdin = new BufferedWriter(new OutputStreamWriter(started.getOutputStream(), StandardCharsets.UTF_8));
                stdout = new BufferedReader(new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8));
                stderr = new BufferedReader(new InputStreamReader(started.getErrorStream(), StandardCharsets.UTF_8));
                return true;
            } catch (IOException ignored) {
                destroyProcessLocked();
            }
        }
        return false;
    }

    private void destroyProcessLocked() {
        closeQuietly(stdin);
        closeQuietly(stdout);
        closeQuietly(stderr);
        stdin = null;
        stdout = null;
        stderr = null;
        if (process != null) {
            Process p = process;
            process = null;
            p.destroy();
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }

    private static final class MarkerOutcome {
        final boolean sawMarker;
        final int exitCode;

        MarkerOutcome(boolean sawMarker, int exitCode) {
            this.sawMarker = sawMarker;
            this.exitCode = exitCode;
        }
    }
}
