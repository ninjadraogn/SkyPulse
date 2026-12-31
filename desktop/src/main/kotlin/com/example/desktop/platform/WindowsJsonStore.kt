package com.example.desktop.platform

import org.json.JSONObject
import java.io.File

/**
 * Atomic, thread-safe local JSON key-value store replacing Android SharedPreferences.
 * Strictly for non-secret settings and caches; secrets MUST go through [WindowsDpapiSecretStore].
 */
class WindowsJsonStore(private val file: File) {
    private val lock = Any()
    private var cache: JSONObject = loadFromDisk()

    private fun loadFromDisk(): JSONObject {
        if (!file.exists()) return JSONObject()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8).trim()
            if (raw.isEmpty()) JSONObject() else JSONObject(raw)
        }.getOrElse { JSONObject() }
    }

    private fun persistLocked() {
        runCatching {
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(cache.toString(2), Charsets.UTF_8)
            WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(tmp)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(cache.toString(2), Charsets.UTF_8)
                tmp.delete()
            }
            WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(file)
        }
    }

    fun getString(key: String, default: String? = null): String? = synchronized(lock) {
        if (!cache.has(key) || cache.isNull(key)) default else cache.optString(key, default)
    }

    fun putString(key: String, value: String) = synchronized(lock) {
        cache.put(key, value)
        persistLocked()
    }

    fun getBoolean(key: String, default: Boolean = false): Boolean = synchronized(lock) {
        if (!cache.has(key) || cache.isNull(key)) default else cache.optBoolean(key, default)
    }

    fun putBoolean(key: String, value: Boolean) = synchronized(lock) {
        cache.put(key, value)
        persistLocked()
    }

    fun getDouble(key: String, default: Double = 0.0): Double = synchronized(lock) {
        if (!cache.has(key) || cache.isNull(key)) default else cache.optDouble(key, default)
    }

    fun putDouble(key: String, value: Double) = synchronized(lock) {
        cache.put(key, value)
        persistLocked()
    }

    fun getLong(key: String, default: Long = 0L): Long = synchronized(lock) {
        if (!cache.has(key) || cache.isNull(key)) default else cache.optLong(key, default)
    }

    fun putLong(key: String, value: Long) = synchronized(lock) {
        cache.put(key, value)
        persistLocked()
    }

    fun getInt(key: String, default: Int = 0): Int = synchronized(lock) {
        if (!cache.has(key) || cache.isNull(key)) default else cache.optInt(key, default)
    }

    fun putInt(key: String, value: Int) = synchronized(lock) {
        cache.put(key, value)
        persistLocked()
    }

    fun remove(key: String) = synchronized(lock) {
        cache.remove(key)
        persistLocked()
    }

    fun clearAll() = synchronized(lock) {
        cache = JSONObject()
        if (file.exists()) file.delete()
    }
}
