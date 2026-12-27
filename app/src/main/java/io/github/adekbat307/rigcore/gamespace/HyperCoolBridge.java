package io.github.adekbat307.rigcore.gamespace;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class HyperCoolBridge {

    private static final String SCAN_WATCHERS_CMD =
            "for f in /proc/[0-9]*/cmdline; do "
            + "pid=${f#/proc/}; pid=${pid%/cmdline}; "
            + "c=$(tr '\\0' ' ' < \"$f\" 2>/dev/null); "
            + "case \"$c\" in *hypercool/common/cpu_watch.sh*|*hypercool/common/rr_watch.sh*) echo \"$pid|$c\" ;; esac; "
            + "done";

    private final ShellExecutor shell;
    private final File pidFile;
    private final List<Integer> activePausedPids = new ArrayList<>();

    public HyperCoolBridge(ShellExecutor shell, File pidFile) {
        this.shell = shell;
        this.pidFile = pidFile;
    }

    public static List<Integer> parseWatcherPids(String procScanOutput) {
        if (procScanOutput == null || procScanOutput.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Set<Integer> pids = new LinkedHashSet<>();
        for (String line : procScanOutput.split("\n")) {
            int sep = line.indexOf('|');
            if (sep <= 0) {
                continue;
            }
            String pidStr = line.substring(0, sep).trim();
            String cmd = line.substring(sep + 1).trim();
            if (isTargetHyperCoolWatcherCmd(cmd)) {
                try {
                    int pid = Integer.parseInt(pidStr);
                    if (pid > 1) {
                        pids.add(pid);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return new ArrayList<>(pids);
    }

    static boolean isTargetHyperCoolWatcherCmd(String cmdline) {
        if (cmdline == null || cmdline.isEmpty()) {
            return false;
        }
        return cmdline.contains("hypercool/common/cpu_watch.sh")
                || cmdline.contains("hypercool/common/rr_watch.sh");
    }

    public synchronized int pauseWatchers() {
        if (!shell.isRootAvailable()) {
            return 0;
        }
        ShellExecutor.ExecResult scan = shell.exec(SCAN_WATCHERS_CMD, 2500L);
        if (!scan.isSuccess() || scan.stdout.isEmpty()) {
            return 0;
        }
        List<Integer> pids = parseWatcherPids(scan.stdout);
        if (pids.isEmpty()) {
            return 0;
        }
        StringBuilder stopCmd = new StringBuilder();
        for (Integer pid : pids) {
            if (stopCmd.length() > 0) stopCmd.append("; ");
            stopCmd.append("kill -STOP ").append(pid).append(" 2>/dev/null");
        }
        shell.exec(stopCmd.toString(), 2000L);
        activePausedPids.clear();
        activePausedPids.addAll(pids);
        writePidFile(pids);
        return pids.size();
    }

    public synchronized int resumeWatchers() {
        if (!shell.isRootAvailable()) {
            return 0;
        }
        Set<Integer> toCheck = new LinkedHashSet<>(activePausedPids);
        toCheck.addAll(readPidFile());
        List<Integer> timedOutPids = new ArrayList<>();
        int resumed = resumeVerifiedPids(toCheck, timedOutPids);
        activePausedPids.clear();
        if (timedOutPids.isEmpty()) {
            deletePidFile();
        } else {
            writePidFile(timedOutPids);
        }
        return resumed;
    }

    public synchronized int recoverOrphanedPausedPids() {
        List<Integer> persisted = readPidFile();
        if (persisted.isEmpty()) {
            return 0;
        }
        if (!shell.isRootAvailable()) {
            return 0;
        }
        List<Integer> timedOutPids = new ArrayList<>();
        int resumed = resumeVerifiedPids(new LinkedHashSet<>(persisted), timedOutPids);
        activePausedPids.clear();
        if (timedOutPids.isEmpty()) {
            deletePidFile();
        } else {
            writePidFile(timedOutPids);
        }
        return resumed;
    }

    public synchronized boolean isPaused() {
        return !activePausedPids.isEmpty();
    }

    private int resumeVerifiedPids(Set<Integer> pids, List<Integer> timedOutOut) {
        int count = 0;
        for (Integer pid : pids) {
            if (pid == null || pid <= 1) {
                continue;
            }
            // Verify /proc/<pid>/cmdline STILL belongs to HyperCool to prevent signaling reused PIDs
            ShellExecutor.ExecResult check = shell.exec(
                    "tr '\\0' ' ' < /proc/" + pid + "/cmdline 2>/dev/null",
                    1500L
            );
            if (check.timedOut) {
                timedOutOut.add(pid);
                continue;
            }
            if (check.isSuccess() && isTargetHyperCoolWatcherCmd(check.stdout)) {
                ShellExecutor.ExecResult cont = shell.exec("kill -CONT " + pid + " 2>/dev/null", 1500L);
                if (cont.timedOut) {
                    timedOutOut.add(pid);
                } else {
                    count++;
                }
            }
        }
        return count;
    }

    private void writePidFile(List<Integer> pids) {
        if (pidFile == null) {
            return;
        }
        try {
            File parent = pidFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            StringBuilder sb = new StringBuilder();
            for (Integer pid : pids) {
                sb.append(pid).append('\n');
            }
            Files.write(pidFile.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private List<Integer> readPidFile() {
        if (pidFile == null || !pidFile.exists()) {
            return Collections.emptyList();
        }
        List<Integer> out = new ArrayList<>();
        try {
            String text = new String(Files.readAllBytes(pidFile.toPath()), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                String t = line.trim();
                if (!t.isEmpty()) {
                    try {
                        int pid = Integer.parseInt(t);
                        if (pid > 1) out.add(pid);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    private void deletePidFile() {
        if (pidFile != null && pidFile.exists()) {
            pidFile.delete();
        }
    }
}
