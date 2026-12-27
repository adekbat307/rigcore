package io.github.adekbat307.rigcore.core;

import java.util.Objects;

public interface ShellExecutor {

    long DEFAULT_TIMEOUT_MS = 4000L;

    final class ExecResult {
        public final int exitCode;
        public final String stdout;
        public final String stderr;
        public final boolean timedOut;

        public ExecResult(int exitCode, String stdout, String stderr, boolean timedOut) {
            this.exitCode = exitCode;
            this.stdout = stdout != null ? stdout : "";
            this.stderr = stderr != null ? stderr : "";
            this.timedOut = timedOut;
        }

        public int exitCode() {
            return exitCode;
        }

        public String stdout() {
            return stdout;
        }

        public String stderr() {
            return stderr;
        }

        public boolean timedOut() {
            return timedOut;
        }

        public boolean isSuccess() {
            return !timedOut && exitCode == 0;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof ExecResult)) {
                return false;
            }
            ExecResult that = (ExecResult) o;
            return exitCode == that.exitCode
                    && timedOut == that.timedOut
                    && stdout.equals(that.stdout)
                    && stderr.equals(that.stderr);
        }

        @Override
        public int hashCode() {
            return Objects.hash(exitCode, stdout, stderr, timedOut);
        }

        @Override
        public String toString() {
            return "ExecResult{exitCode=" + exitCode
                    + ", timedOut=" + timedOut
                    + ", stdout=" + stdout
                    + ", stderr=" + stderr + '}';
        }
    }

    ExecResult exec(String command, long timeoutMs);

    default ExecResult exec(String command) {
        return exec(command, DEFAULT_TIMEOUT_MS);
    }

    boolean isRootAvailable();

    default boolean peekRootAvailable() {
        return isRootAvailable();
    }

    boolean recheckRoot();
}
