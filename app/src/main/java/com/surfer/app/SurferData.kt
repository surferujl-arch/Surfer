package com.surfer.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AppGroup(
    val id: String,
    val name: String,
    val packages: Set<String>,
    val hourlyLimitMinutes: Int
)

object SurferStorage {
    private const val PREFS_NAME = "surfer_prefs"
    private const val KEY_GROUPS = "app_groups"
    private const val KEY_USE_CUSTOM_MSG = "use_custom_msg"
    private const val KEY_CUSTOM_MSG = "custom_msg"
    private const val KEY_DELAY_SECONDS = "delay_seconds"

    const val DEFAULT_MESSAGE = "Do you really want to open this intentionally?"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getGroups(context: Context): List<AppGroup> {
        val raw = prefs(context).getString(KEY_GROUPS, "[]") ?: "[]"
        val array = JSONArray(raw)
        val result = mutableListOf<AppGroup>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val pkgArray = obj.getJSONArray("packages")
            val pkgs = mutableSetOf<String>()
            for (j in 0 until pkgArray.length()) {
                pkgs.add(pkgArray.getString(j))
            }
            result.add(
                AppGroup(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    packages = pkgs,
                    hourlyLimitMinutes = obj.getInt("hourlyLimitMinutes")
                )
            )
        }
        return result
    }

    fun saveGroups(context: Context, groups: List<AppGroup>) {
        val array = JSONArray()
        groups.forEach { group ->
            val obj = JSONObject().apply {
                put("id", group.id)
                put("name", group.name)
                put("hourlyLimitMinutes", group.hourlyLimitMinutes)
                put("packages", JSONArray(group.packages.toList()))
            }
            array.put(obj)
        }
        prefs(context).edit().putString(KEY_GROUPS, array.toString()).apply()
    }

    fun findGroupForPackage(context: Context, packageName: String): AppGroup? {
        return getGroups(context).firstOrNull { it.packages.contains(packageName) }
    }

    fun isUseCustomMessage(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USE_CUSTOM_MSG, false)

    fun setUseCustomMessage(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_USE_CUSTOM_MSG, enabled).apply()
    }

    fun getCustomMessage(context: Context): String =
        prefs(context).getString(KEY_CUSTOM_MSG, "") ?: ""

    fun setCustomMessage(context: Context, message: String) {
        prefs(context).edit().putString(KEY_CUSTOM_MSG, message).apply()
    }

    fun getActiveBannerMessage(context: Context): String {
        val custom = getCustomMessage(context).trim()
        return if (isUseCustomMessage(context) && custom.isNotEmpty()) custom else DEFAULT_MESSAGE
    }

    fun getDelaySeconds(context: Context): Int =
        prefs(context).getInt(KEY_DELAY_SECONDS, 10)

    fun setDelaySeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_DELAY_SECONDS, seconds.coerceIn(3, 120)).apply()
    }

    private fun currentHourBucket(): Long = System.currentTimeMillis() / 3_600_000L

    fun getUsedSecondsThisHour(context: Context, groupId: String): Int {
        val p = prefs(context)
        val savedBucket = p.getLong("bucket_$groupId", -1L)
        val nowBucket = currentHourBucket()
        if (savedBucket != nowBucket) {
            p.edit()
                .putLong("bucket_$groupId", nowBucket)
                .putInt("used_$groupId", 0)
                .apply()
            return 0
        }
        return p.getInt("used_$groupId", 0)
    }

    fun addUsedSeconds(context: Context, groupId: String, deltaSeconds: Int): Int {
        val current = getUsedSecondsThisHour(context, groupId)
        val updated = current + deltaSeconds
        prefs(context).edit()
            .putLong("bucket_$groupId", currentHourBucket())
            .putInt("used_$groupId", updated)
            .apply()
        return updated
    }
}
