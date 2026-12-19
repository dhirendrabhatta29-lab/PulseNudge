package com.pulsenudge.wear.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pulsenudge.wear.data.WearPrefs

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val config = WearPrefs(context).getConfig()
            NudgeScheduler.scheduleAll(context, config)
        }
    }
}
