package io.github.adekbat307.rigcore.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import io.github.adekbat307.rigcore.gamespace.HyperCoolBridge;

import java.io.File;

public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        // Temp-root design: NEVER write CPU/GPU/ZRAM on boot.
        // Only recover any orphaned HyperCool PIDs and restart user-enabled services.
        HyperCoolBridge bridge = new HyperCoolBridge(
                RootShell.getInstance(),
                new File(context.getFilesDir(), "hypercool_paused_pids.txt")
        );
        new Thread(bridge::recoverOrphanedPausedPids, "em2-boot-recover").start();
        CoreForegroundService.syncService(context);
    }
}
