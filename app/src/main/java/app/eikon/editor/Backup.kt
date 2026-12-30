package app.eikon.editor

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Backup local: projetos + configurações + perfil, num único .zip. */
fun exportBackup(context: Context, output: OutputStream): Boolean {
    return try {
        ZipOutputStream(output.buffered()).use { zip ->
            val prefs = context.getSharedPreferences(
                "eikon_settings", Context.MODE_PRIVATE
            )
            val settings = JSONObject()
            for ((key, value) in prefs.all) {
                when (value) {
                    is String, is Boolean, is Int, is Long, is Float ->
                        settings.put(key, value)
                }
            }
            val meta = JSONObject()
                .put("app", "Eikon")
                .put("backupVersion", 1)
                .put("createdAt", System.currentTimeMillis())
                .put("settings", settings)
            zip.putNextEntry(ZipEntry("eikon-backup.json"))
            zip.write(meta.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            val photo = File(context.filesDir, "profile.jpg")
            if (photo.isFile) {
                zip.putNextEntry(ZipEntry("profile.jpg"))
                photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            val wallpaper = File(context.filesDir, "home_wallpaper.jpg")
            if (wallpaper.isFile) {
                zip.putNextEntry(ZipEntry("home_wallpaper.jpg"))
                wallpaper.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            val fonts = File(context.filesDir, "fonts")
            if (fonts.isDirectory) {
                fonts.listFiles()?.filter { it.isFile }?.forEach { file ->
                    zip.putNextEntry(ZipEntry("fonts/${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            val root = projectsDir(context)
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.relativeTo(root).path
                zip.putNextEntry(ZipEntry("projects/$relative"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        true
    } catch (_: Throwable) {
        false
    }
}

fun importBackup(context: Context, input: InputStream): Int {
    var restoredProjects = 0
    var validBackup = false
    var entries = 0
    var totalBytes = 0L
    val root = projectsDir(context)
    val canonicalRoot = root.canonicalPath
    val fontsRoot = File(context.filesDir, "fonts")
    ZipInputStream(input.buffered()).use { zip ->
        fun copyLimited(out: OutputStream): Boolean {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = zip.read(buffer)
                if (read < 0) break
                totalBytes += read
                if (totalBytes > 512L * 1024 * 1024) return false
                out.write(buffer, 0, read)
            }
            return true
        }
        var entry = zip.nextEntry
        while (entry != null) {
            if (++entries > 5000) break
            val name = entry.name
            when {
                name == "eikon-backup.json" || name == "touch-studio-backup.json" -> {
                    val bytes = zip.readBytes()
                    totalBytes += bytes.size
                    if (bytes.size <= 2 * 1024 * 1024) {
                        val meta = JSONObject(bytes.toString(Charsets.UTF_8))
                        if (meta.optString("app") in listOf("Eikon", "Touch Studio")) {
                            validBackup = true
                            val settings = meta.optJSONObject("settings")
                            if (settings != null) {
                                val editor = context.getSharedPreferences(
                                    "eikon_settings", Context.MODE_PRIVATE
                                ).edit()
                                val keys = settings.keys()
                                while (keys.hasNext()) {
                                    val key = keys.next()
                                    if (key.length > 128) continue
                                    when (val value = settings.get(key)) {
                                        is String -> if (value.length <= 100_000) editor.putString(key, value)
                                        is Boolean -> editor.putBoolean(key, value)
                                        is Int -> editor.putInt(key, value)
                                        is Long -> editor.putLong(key, value)
                                        is Double -> if (value.isFinite()) editor.putFloat(key, value.toFloat())
                                    }
                                }
                                editor.apply()
                            }
                        }
                    }
                }
                name == "profile.jpg" && !entry.isDirectory -> {
                    File(context.filesDir, "profile.jpg").outputStream().use { copyLimited(it) }
                }
                name == "home_wallpaper.jpg" && !entry.isDirectory -> {
                    File(context.filesDir, "home_wallpaper.jpg").outputStream().use { copyLimited(it) }
                }
                name.startsWith("fonts/") && !entry.isDirectory -> {
                    val fileName = File(name.removePrefix("fonts/")).name
                    if (fileName.isNotBlank()) {
                        fontsRoot.mkdirs()
                        File(fontsRoot, fileName).outputStream().use { copyLimited(it) }
                    }
                }
                name.startsWith("projects/") && !entry.isDirectory -> {
                    val relative = name.removePrefix("projects/")
                    val target = File(root, relative)
                    if (target.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                        target.parentFile?.mkdirs()
                        val ok = target.outputStream().use { copyLimited(it) }
                        if (ok && relative.count { it == '/' } == 1) restoredProjects++
                    }
                }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
    return if (validBackup) restoredProjects else -1
}
