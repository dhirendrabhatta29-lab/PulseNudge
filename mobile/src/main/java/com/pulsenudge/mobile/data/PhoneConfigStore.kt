package com.pulsenudge.mobile.data

import android.content.Context
import com.pulsenudge.common.ScheduleConfig

class PhoneConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("pulsenudge_phone_cfg", Context.MODE_PRIVATE)

    fun load(): ScheduleConfig {
        val raw = prefs.getString(KEY_CFG, null) ?: return ScheduleConfig()
        return ScheduleConfig.fromJson(raw)
    }

    fun save(config: ScheduleConfig) {
        prefs.edit().putString(KEY_CFG, config.toJson()).apply()
    }

    companion object {
        private const val KEY_CFG = "schedule_config"
    }
}
