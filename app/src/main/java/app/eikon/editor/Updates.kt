@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.eikon.editor

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.io.IOException
import kotlinx.coroutines.delay
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val UPDATE_REPO = "zedisspp/Eikon"
private const val UPDATE_ASSET = "Eikon.apk"

private class NoReleaseException : Exception("no-release")

private data class ReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val pageUrl: String
)

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val latest: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState
    data class Ready(val release: ReleaseInfo, val file: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

private fun currentVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: "0"

private fun versionParts(version: String): List<Int> =
    version.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-').substringBefore('+')
        .split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

private fun isNewer(candidate: String, current: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private fun openConnection(url: String): HttpURLConnection {
    var current = url
    repeat(6) {
        val connection = URL(current).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15000
        connection.readTimeout = 60000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Eikon-Android")
        val code = connection.responseCode
        if (code in 300..399) {
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) error("Redirecionamento inválido")
            current = URL(URL(current), location).toString()
        } else {
            if (code !in 200..299) {
                connection.disconnect()
                if (code == 404) throw NoReleaseException() else error("GitHub respondeu $code")
            }
            return connection
        }
    }
    error("Muitos redirecionamentos")
}

private fun friendlyUpdateError(error: Throwable): String = when {
    error is NoReleaseException ->
        "A versão publicada não traz o arquivo de atualização"
    error is UnknownHostException ->
        "Não consegui acessar o GitHub. Verifique sua internet e tente de novo. Se continuar, desative VPN ou DNS privado nas configurações do Android."
    error is IOException ->
        "A conexão falhou. Verifique sua internet e toque em Verificar novamente."
    else -> error.message ?: "Não foi possível verificar"
}

private fun fetchLatestViaWeb(): ReleaseInfo {
    var current = "https://github.com/$UPDATE_REPO/releases/latest"
    repeat(6) {
        val connection = URL(current).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.setRequestProperty("User-Agent", "Eikon-Android")
        val code = connection.responseCode
        val location = connection.getHeaderField("Location")
        connection.disconnect()
        if (code in 300..399 && !location.isNullOrBlank()) {
            current = URL(URL(current), location).toString()
            val tag = current.substringAfter("/releases/tag/", "")
                .substringBefore('/').substringBefore('?')
            if (tag.isNotBlank() && !current.endsWith("/releases/latest")) {
                return ReleaseInfo(
                    tag = tag,
                    version = tag.removePrefix("v").removePrefix("V"),
                    notes = "",
                    downloadUrl = "https://github.com/$UPDATE_REPO/releases/download/$tag/$UPDATE_ASSET",
                    sizeBytes = -1L,
                    pageUrl = current
                )
            }
        } else if (code == 404) {
            throw NoReleaseException()
        } else if (code !in 200..299) {
            error("GitHub respondeu $code")
        } else {
            throw NoReleaseException()
        }
    }
    throw NoReleaseException()
}

private fun fetchLatestViaApi(): ReleaseInfo {
    val connection = openConnection("https://api.github.com/repos/$UPDATE_REPO/releases/latest")
    val text = connection.inputStream.bufferedReader().use { it.readText() }
    connection.disconnect()
    val json = JSONObject(text)
    if (json.optBoolean("draft") || json.optBoolean("prerelease")) {
        throw NoReleaseException()
    }
    val tag = json.optString("tag_name").ifBlank { error("Release sem versão") }
    val assets = json.optJSONArray("assets") ?: error("Release sem APK")
    var chosen: JSONObject? = null
    var fallback: JSONObject? = null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        if (name.equals(UPDATE_ASSET, ignoreCase = true)) chosen = asset
        else if (name.endsWith(".apk", ignoreCase = true) && fallback == null) fallback = asset
    }
    val asset = chosen ?: fallback ?: error("A versão publicada não traz o arquivo de atualização")
    return ReleaseInfo(
        tag = tag,
        version = tag.removePrefix("v").removePrefix("V"),
        notes = json.optString("body").trim(),
        downloadUrl = asset.optString("browser_download_url")
            .ifBlank { error("Download indisponível") },
        sizeBytes = asset.optLong("size", -1L),
        pageUrl = json.optString("html_url")
    )
}


private suspend fun fetchLatestRelease(): ReleaseInfo? {
    var lastError: Throwable? = null
    repeat(3) { attempt ->
        try {
            return withContext(Dispatchers.IO) { fetchLatestViaApi() }
        } catch (error: NoReleaseException) {
            return null
        } catch (error: Throwable) {
            lastError = error
            if (attempt < 2) delay(1200L * (attempt + 1))
        }
    }
    try {
        return withContext(Dispatchers.IO) { fetchLatestViaWeb() }
    } catch (error: NoReleaseException) {
        return null
    } catch (error: Throwable) {
        throw lastError ?: error
    }
}

private fun signingDigests(info: PackageInfo): Set<String> {
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners?.toList().orEmpty()
    } else {
        @Suppress("DEPRECATION") info.signatures?.toList().orEmpty()
    }
    return signatures.map { signature ->
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }.toSet()
}

private fun verifyApk(context: Context, file: File, release: ReleaseInfo) {
    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
    }
    val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        ?: error("O arquivo baixado não é um APK válido")
    if (archive.packageName != context.packageName) error("O APK não é do Eikon")
    val archiveVersion = archive.versionName ?: ""
    if (archiveVersion.isNotBlank() && !isNewer(archiveVersion, currentVersion(context)) &&
        archiveVersion != release.version
    ) error("A versão do APK não confere com a release")
    val current = context.packageManager.getPackageInfo(context.packageName, flags)
    val currentDigests = signingDigests(current)
    val archiveDigests = signingDigests(archive)
    if (currentDigests.isNotEmpty() && archiveDigests.isNotEmpty() &&
        currentDigests.intersect(archiveDigests).isEmpty()
    ) error("A assinatura do APK é diferente da instalada")
}

private suspend fun downloadRelease(
    context: Context,
    release: ReleaseInfo,
    onProgress: (Float) -> Unit
): File = withContext(Dispatchers.IO) {
    val directory = File(context.cacheDir, "updates").apply { mkdirs() }
    val target = File(directory, UPDATE_ASSET)
    val temporary = File(directory, "$UPDATE_ASSET.part")
    temporary.delete()
    val connection = openConnection(release.downloadUrl)
    val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
    var downloaded = 0L
    connection.inputStream.use { input ->
        temporary.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                downloaded += read
                if (total > 0) {
                    val progress = (downloaded.toFloat() / total).coerceIn(0f, 1f)
                    withContext(Dispatchers.Main) { onProgress(progress) }
                }
            }
        }
    }
    connection.disconnect()
    if (downloaded <= 0L || (total > 0 && downloaded < total)) {
        temporary.delete()
        error("Download incompleto, tente novamente")
    }
    verifyApk(context, temporary, release)
    target.delete()
    if (!temporary.renameTo(target)) {
        temporary.copyTo(target, overwrite = true)
        temporary.delete()
    }
    target
}

private fun installApk(context: Context, file: File): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
    ) {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    context.startActivity(
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    return true
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024f / 1024f)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024f)
    else -> "$bytes B"
}

@Composable
internal fun UpdatesContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember { currentVersion(context) }
    val haptic = rememberHapticClick()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var needsInstallPermission by remember { mutableStateOf(false) }

    fun check() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        scope.launch {
            state = runCatching { fetchLatestRelease() }.fold(
                onSuccess = { release ->
                    if (release != null && isNewer(release.version, installed)) {
                        UpdateState.Available(release)
                    } else {
                        UpdateState.UpToDate(release?.version ?: installed)
                    }
                },
                onFailure = { UpdateState.Error(friendlyUpdateError(it)) }
            )
        }
    }

    fun download(release: ReleaseInfo) {
        needsInstallPermission = false
        state = UpdateState.Downloading(release, 0f)
        scope.launch {
            runCatching {
                downloadRelease(context, release) { progress ->
                    state = UpdateState.Downloading(release, progress)
                }
            }.fold(
                onSuccess = { file ->
                    state = UpdateState.Ready(release, file)
                    needsInstallPermission = !installApk(context, file)
                },
                onFailure = {
                    state = UpdateState.Error(friendlyUpdateError(it))
                }
            )
        }
    }

    LaunchedEffect(Unit) { check() }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            tr("Versão instalada: ") + installed,
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
        Column(Modifier.padding(14.dp)) {
        when (val current = state) {
            UpdateState.Idle, UpdateState.Checking -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(tr("Procurando atualização no GitHub…"), fontSize = 13.5.sp)
                }
            }
            is UpdateState.UpToDate -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("Você já está na versão mais atualizada"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            tr("Versão instalada: ") + installed,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            is UpdateState.Available -> {
                Text(
                    tr("Nova versão disponível: ") + current.release.version,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                val size = formatBytes(current.release.sizeBytes)
                if (size.isNotEmpty()) {
                    Text(
                        "$UPDATE_ASSET • $size", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (current.release.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        current.release.notes, fontSize = 13.sp, maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { haptic(); download(current.release) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Baixar e instalar"))
                }
            }
            is UpdateState.Downloading -> {
                Text(
                    tr("Baixando Eikon ") + current.release.version + "…",
                    fontSize = 13.5.sp, fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { current.progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${(current.progress * 100).toInt()}%",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is UpdateState.Ready -> {
                Text(
                    tr("Download concluído. Confirme a instalação no Android."),
                    fontSize = 13.5.sp
                )
                if (needsInstallPermission) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("Permita instalar apps pelo Eikon e toque em Instalar novamente."),
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        haptic()
                        needsInstallPermission = !installApk(context, current.file)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Filled.InstallMobile, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Instalar agora"))
                }
            }
            is UpdateState.Error -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Error, contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr(current.message), fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                }
            }
        }

        }
        }
        if (state !is UpdateState.Checking && state !is UpdateState.Downloading) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { haptic(); check() },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Verificar novamente"))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Fonte: github.com/zedisspp/Eikon • arquivo Eikon.apk"),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
