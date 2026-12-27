package io.github.adekbat307.rigcore.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

public final class RootShell implements ShellExecutor {

    private static final String[] SU_CANDIDATES = {
            "su",
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su"
    };

    private static final long ROOT_PROBE_TIMEOUT_MS = 6000L;
    private static final long MAX_TIMEOUT_MS = 300_000L;
    private static final Pattern UID_ZERO_PATTERN = Pattern.compile("\\buid=0\\b");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final RootShell INSTANCE = new RootShell();

    private final Object execLock = new Object();
    private final AtomicLong commandSeq = new AtomicLong(0L);
    private final String[] shellCandidates;
    private final boolean requireUidZero;
    private final ExecutorService readerPool;

    private volatile Boolean rootAvailableCache;
    private int consecutiveSessionFailures = 0;
    private Process process;
    private OutputStream rawStdin;
    private InputStream rawStdout;
    private InputStream rawStderr;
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
    public boolean peekRootAvailable() {
        return Boolean.TRUE.equals(rootAvailableCache);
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
            consecutiveSessionFailures = 0;
            ExecResult probe = execInternalLocked("id", ROOT_PROBE_TIMEOUT_MS);
            boolean available = probe.isSuccess()
                    && (!requireUidZero || UID_ZERO_PATTERN.matcher(probe.stdout).find());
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
        long effectiveTimeout = timeoutMs > 0L
                ? Math.min(timeoutMs, MAX_TIMEOUT_MS)
                : DEFAULT_TIMEOUT_MS;
        synchronized (execLock) {
            if (rootAvailableCache == null) {
                if (!recheckRoot()) {
                    return new ExecResult(-1, "", "Root unavailable", false);
                }
            } else if (Boolean.FALSE.equals(rootAvailableCache)) {
                return new ExecResult(-1, "", "Root unavailable", false);
            }
            return execInternalLocked(command, effectiveTimeout);
        }
    }

    public void close() {
        synchronized (execLock) {
            destroyProcessLocked();
            if (this != INSTANCE) {
                readerPool.shutdownNow();
            }
        }
    }

    private ExecResult execInternalLocked(String command, long timeoutMs) {
        if (!ensureSessionLocked()) {
            return new ExecResult(-1, "", "Unable to start shell process", false);
        }

        long id = commandSeq.incrementAndGet();
        String nonce = Long.toHexString(RANDOM.nextLong() & 0x7FFFFFFFFFFFFFFFL);
        String outMarker = "__EM2_OUT_" + id + "_" + nonce + "__:";
        String errMarker = "__EM2_ERR_" + id + "_" + nonce + "__";

        StringBuilder payload = new StringBuilder(command.length() + 160);
        payload.append(command);
        if (!command.endsWith("\n")) {
            payload.append('\n');
        }
        payload.append("\n__rc_rc=$?\n");
        payload.append("printf '%s%d\\n' '").append(outMarker).append("' \"$__rc_rc\"\n");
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

        StringBuilder outBuf = new StringBuilder();
        StringBuilder errBuf = new StringBuilder();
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
                consecutiveSessionFailures++;
                if (consecutiveSessionFailures >= 2) {
                    rootAvailableCache = false;
                }
                int fallbackExit = outOutcome.sawMarker ? outOutcome.exitCode : -1;
                return new ExecResult(fallbackExit, outBuf.toString(), errBuf.toString(), false);
            }
            consecutiveSessionFailures = 0;
            return new ExecResult(outOutcome.exitCode, outBuf.toString(), errBuf.toString(), false);
        } catch (TimeoutException te) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            return new ExecResult(-1, "", "Command timed out", true);
        } catch (InterruptedException ie) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            Thread.currentThread().interrupt();
            return new ExecResult(-1, "", "Interrupted", false);
        } catch (ExecutionException ee) {
            outFuture.cancel(true);
            errFuture.cancel(true);
            destroyProcessLocked();
            Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
            return new ExecResult(-1, "", "Shell read failed: " + cause.getMessage(), false);
        }
    }

    private static long remainingMillis(long deadlineNanos) {
        long remaining = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
        return Math.max(1L, remaining);
    }

    private static MarkerOutcome readUntilMarker(
            BufferedReader reader,
            String marker,
            StringBuilder target,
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
                rawStdin = started.getOutputStream();
                rawStdout = started.getInputStream();
                rawStderr = started.getErrorStream();
                stdin = new BufferedWriter(new OutputStreamWriter(rawStdin, StandardCharsets.UTF_8));
                stdout = new BufferedReader(new InputStreamReader(rawStdout, StandardCharsets.UTF_8));
                stderr = new BufferedReader(new InputStreamReader(rawStderr, StandardCharsets.UTF_8));
                return true;
            } catch (IOException ignored) {
                destroyProcessLocked();
            }
        }
        return false;
    }

    private void destroyProcessLocked() {
        // Destroy the process and close raw streams FIRST so we never block on BufferedReader.lock
        Process p = process;
        OutputStream in = rawStdin;
        InputStream out = rawStdout;
        InputStream err = rawStderr;
        process = null;
        rawStdin = null;
        rawStdout = null;
        rawStderr = null;
        stdin = null;
        stdout = null;
        stderr = null;

        if (p != null) {
            p.destroyForcibly();
        }
        closeQuietly(in);
        closeQuietly(out);
        closeQuietly(err);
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
