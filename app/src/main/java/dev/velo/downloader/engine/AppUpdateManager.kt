package dev.velo.downloader.engine

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ReleaseAssetInfo(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256Digest: String? = null
)

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkAsset: ReleaseAssetInfo
)

object AppUpdateManager {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/pedrammo1/velo/releases/latest"

    @Volatile
    private var cachedReleaseETag: String? = null

    @Volatile
    private var cachedReleaseTag: String? = null

    @Volatile
    private var cachedReleaseNotes: String = ""

    @Volatile
    private var cachedAssets: List<ReleaseAssetInfo> = emptyList()

    fun parseVersionNumbers(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parseVersionNumbers(remoteVersion)
        val current = parseVersionNumbers(currentVersion)
        if (remote.isEmpty() || current.isEmpty()) return false
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    fun selectBestApkAsset(
        assets: List<ReleaseAssetInfo>,
        supportedAbis: Array<String>
    ): ReleaseAssetInfo? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null

        for (abi in supportedAbis) {
            val match = apkAssets.firstOrNull {
                it.name.contains(abi, ignoreCase = true)
            }
            if (match != null) return match
        }

        return apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apkAssets.first()
    }

    suspend fun fetchLatestRelease(
        client: OkHttpClient,
        supportedAbis: Array<String> = Build.SUPPORTED_ABIS,
        apiUrl: String = LATEST_RELEASE_API
    ): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Velo-Android-Updater")
                .get()
            if (apiUrl == LATEST_RELEASE_API) {
                cachedReleaseETag?.let { reqBuilder.header("If-None-Match", it) }
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                if (res.code == 304 && apiUrl == LATEST_RELEASE_API && cachedReleaseTag != null && cachedAssets.isNotEmpty()) {
                    val tag = cachedReleaseTag!!
                    val bestApk = selectBestApkAsset(cachedAssets, supportedAbis)
                        ?: throw IllegalStateException("No compatible APK asset found in release $tag")
                    return@runCatching AppReleaseInfo(
                        tagName = tag,
                        versionName = tag.removePrefix("v").removePrefix("V"),
                        releaseNotes = cachedReleaseNotes,
                        apkAsset = bestApk
                    )
                }
                if (!res.isSuccessful) {
                    throw IllegalStateException("GitHub API returned HTTP ${res.code}")
                }
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                val tag = json.optString("tag_name").trim()
                if (tag.isEmpty()) throw IllegalStateException("Release tag missing")
                val body = json.optString("body").trim()
                val assetsArray = json.optJSONArray("assets")
                val assets = mutableListOf<ReleaseAssetInfo>()
                if (assetsArray != null) {
                    for (i in 0 until assetsArray.length()) {
                        val item = assetsArray.optJSONObject(i) ?: continue
                        val name = item.optString("name")
                        val url = item.optString("browser_download_url")
                        val size = item.optLong("size", -1L)
                        val rawDigest = item.optString("digest").trim()
                        val sha256 = rawDigest
                            .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                            ?.substringAfter(':')
                            ?.trim()
                            ?.takeIf { it.length == 64 }
                        if (name.isNotBlank() && url.isNotBlank()) {
                            assets.add(ReleaseAssetInfo(name, url, size, sha256))
                        }
                    }
                }
                if (apiUrl == LATEST_RELEASE_API) {
                    res.header("ETag")?.let { etag ->
                        cachedReleaseETag = etag
                        cachedReleaseTag = tag
                        cachedReleaseNotes = body
                        cachedAssets = assets
                    }
                }
                val bestApk = selectBestApkAsset(assets, supportedAbis)
                    ?: throw IllegalStateException("No compatible APK asset found in release $tag")

                AppReleaseInfo(
                    tagName = tag,
                    versionName = tag.removePrefix("v").removePrefix("V"),
                    releaseNotes = body,
                    apkAsset = bestApk
                )
            }
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        client: OkHttpClient,
        release: AppReleaseInfo,
        requireDigest: Boolean = true,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val expectedSha = release.apkAsset.sha256Digest?.trim()?.takeIf { it.isNotEmpty() }
            if (requireDigest && expectedSha == null) {
                throw SecurityException("Release asset is missing required SHA-256 digest")
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name != release.apkAsset.name) old.delete()
            }

            val destFile = File(updatesDir, FileCategoryResolver.sanitizeFileName(release.apkAsset.name))
            if (destFile.exists() && expectedSha != null) {
                val cachedSha = computeFileSha256(destFile)
                if (cachedSha.equals(expectedSha, ignoreCase = true)) {
                    onProgress(destFile.length(), destFile.length())
                    return@runCatching destFile
                }
                destFile.delete()
            }

            val tempFile = File(updatesDir, "${destFile.name}.tmp")

            val request = Request.Builder()
                .url(release.apkAsset.downloadUrl)
                .header("User-Agent", "Velo-Android-Updater")
                .get()
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${res.code})")
                }
                val body = res.body ?: throw IllegalStateException("Empty update response")
                val total = body.contentLength().takeIf { it > 0L } ?: release.apkAsset.sizeBytes
                var downloaded = 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (total > 0L && downloaded >= total)) {
                                lastEmit = now
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
            }

            if (expectedSha != null) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    tempFile.delete()
                    throw SecurityException("APK SHA-256 checksum mismatch (update aborted)")
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            destFile
        }
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) {
            Toast.makeText(context, "Update file not found", Toast.LENGTH_SHORT).show()
            return false
        }

        if (!verifyApkSignatureMatchesInstalled(context, apkFile)) {
            apkFile.delete()
            Toast.makeText(
                context,
                "Update signature does not match installed app",
                Toast.LENGTH_LONG
            ).show()
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                "Allow Velo to install updates, then tap Install Update",
                Toast.LENGTH_LONG
            ).show()
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return false
        }

        val authority = "${context.packageName}.fileprovider"
        val apkUri = runCatching {
            FileProvider.getUriForFile(context, authority, apkFile)
        }.getOrNull() ?: return false

        val mime = "application/vnd.android.package-archive"
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, mime)
            clipData = ClipData.newRawUri(apkFile.name, apkUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    private fun verifyApkSignatureMatchesInstalled(context: Context, apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            val installedCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                extractSignersSha256(info)
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                extractLegacySignersSha256(info)
            }
            if (installedCerts.isEmpty()) return false

            val archiveCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val archiveInfo = pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                ) ?: return false
                extractSignersSha256(archiveInfo)
            } else {
                @Suppress("DEPRECATION")
                val archiveInfo = pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNATURES
                ) ?: return false
                extractLegacySignersSha256(archiveInfo)
            }

            archiveCerts.any { it in installedCerts }
        }.getOrDefault(false)
    }

    private fun extractSignersSha256(info: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptySet()
        val signingInfo = info.signingInfo ?: return emptySet()
        val signers = signingInfo.apkContentsSigners ?: return emptySet()
        return signers.map { sig -> sha256Hex(sig.toByteArray()) }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun extractLegacySignersSha256(info: PackageInfo): Set<String> {
        val sigs = info.signatures ?: return emptySet()
        return sigs.map { sig -> sha256Hex(sig.toByteArray()) }.toSet()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
