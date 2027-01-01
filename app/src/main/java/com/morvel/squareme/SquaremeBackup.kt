package com.morvel.squareme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Local, user-controlled backup of Squareme launcher preferences and custom wallpapers.
 * Android runtime permissions are intentionally not included because Android does not
 * allow applications to grant these permissions through a backup restore.
 */
internal object SquaremeBackup {
    private const val PREFS_NAME = "launcher"
    private const val BACKUP_ENTRY = "squareme_backup.json"
    private const val BACKUP_VERSION = 1
    private const val MAX_JSON_BYTES = 2 * 1024 * 1024
    private const val MAX_WALLPAPER_BYTES = 32 * 1024 * 1024
    private val wallpaperNames = listOf("launcher_background.jpg", "liquid_glass_background.jpg")

    fun create(context: Context, destination: Uri): Boolean = runCatching {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = JSONObject()
            .put("version", BACKUP_VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("preferences", encodePreferences(preferences.all))

        val resolver = context.contentResolver
        val output = resolver.openOutputStream(destination, "w") ?: return false
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(BACKUP_ENTRY))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            wallpaperNames.forEach { name ->
                val file = File(context.filesDir, name)
                if (file.isFile && file.length() in 1..MAX_WALLPAPER_BYTES.toLong()) {
                    zip.putNextEntry(ZipEntry(name))
                    file.inputStream().buffered().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        true
    }.getOrDefault(false)

    fun restore(context: Context, source: Uri): Boolean = runCatching {
        val entries = mutableMapOf<String, ByteArray>()
        val input = context.contentResolver.openInputStream(source) ?: return false
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val limit = when (entry.name) {
                        BACKUP_ENTRY -> MAX_JSON_BYTES
                        in wallpaperNames -> MAX_WALLPAPER_BYTES
                        else -> return false
                    }
                    if (entries.containsKey(entry.name)) return false
                    val bytes = readLimited(zip, limit) ?: return false
                    entries[entry.name] = bytes
                }
                zip.closeEntry()
            }
        }

        val jsonBytes = entries[BACKUP_ENTRY] ?: return false
        val root = JSONObject(String(jsonBytes, Charsets.UTF_8))
        if (root.optInt("version", -1) != BACKUP_VERSION) return false
        val preferenceData = root.optJSONObject("preferences") ?: return false
        val decoded = decodePreferences(preferenceData) ?: return false

        // Validate wallpaper images before changing any saved preferences.
        val stagedWallpapers = mutableMapOf<String, ByteArray>()
        wallpaperNames.forEach { name ->
            val bytes = entries[name] ?: return@forEach
            if (bytes.isEmpty()) return false
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
            stagedWallpapers[name] = bytes
        }

        // Permission grants are controlled by Android and cannot be restored from a file.
        decoded.remove("live_notification_permission_pending")
        decoded["live_notification_tiles_enabled"] = false

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit().clear()
        decoded.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        if (!editor.commit()) return false

        wallpaperNames.forEach { name ->
            val target = File(context.filesDir, name)
            val bytes = stagedWallpapers[name]
            if (bytes == null) {
                target.delete()
            } else {
                val temp = File(context.filesDir, "$name.restore")
                temp.outputStream().buffered().use { it.write(bytes) }
                if (target.exists() && !target.delete()) return false
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return false
                }
            }
        }
        true
    }.getOrDefault(false)

    private fun encodePreferences(values: Map<String, *>): JSONObject {
        val result = JSONObject()
        values.forEach { (key, value) ->
            val item = when (value) {
                is String -> JSONObject().put("type", "string").put("value", value)
                is Boolean -> JSONObject().put("type", "boolean").put("value", value)
                is Int -> JSONObject().put("type", "int").put("value", value)
                is Long -> JSONObject().put("type", "long").put("value", value)
                is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
                is Set<*> -> JSONObject().put("type", "string_set").put(
                    "value",
                    JSONArray().apply { value.filterIsInstance<String>().forEach { item -> put(item) } }
                )
                else -> null
            }
            if (item != null) result.put(key, item)
        }
        return result
    }

    private fun decodePreferences(json: JSONObject): MutableMap<String, Any>? {
        val values = mutableMapOf<String, Any>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = json.optJSONObject(key) ?: return null
            val value = when (item.optString("type")) {
                "string" -> item.optString("value")
                "boolean" -> item.optBoolean("value")
                "int" -> item.optInt("value")
                "long" -> item.optLong("value")
                "float" -> item.optDouble("value").toFloat()
                "string_set" -> {
                    val array = item.optJSONArray("value") ?: return null
                    buildSet {
                        for (index in 0 until array.length()) add(array.optString(index))
                    }
                }
                else -> return null
            }
            values[key] = value
        }
        return values
    }

    private fun readLimited(zip: ZipInputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = zip.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
