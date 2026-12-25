package com.rcmiku.music.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.githubMirrorPrefixKey
import com.rcmiku.music.constants.ignoredUpdateTagKey
import com.rcmiku.music.constants.lastUpdateCheckMsKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AvailableUpdate(
    val tagName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkName: String?,
    val apkSizeBytes: Long,
    val rawDownloadUrl: String?,
    val expectedSha256: String? = null
)

/**
 * Lightweight GitHub Releases updater using JDK HttpURLConnection (zero extra deps)
 * with HTTPS-only mirror enforcement, SHA-256 integrity verification, and signing
 * certificate consistency verification before allowing installation.
 */
object AppUpdateManager {

    const val RELEASES_LATEST_API = "https://api.github.com/repos/DfFreee/Snowflake/releases/latest"
    const val RELEASES_LATEST_WEB = "https://github.com/DfFreee/Snowflake/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/DfFreee/Snowflake/releases"
    private const val RELEASES_DOWNLOAD_BASE = "https://github.com/DfFreee/Snowflake/releases/download"
    private const val SILENT_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    private val tagFromLocationRegex = Regex("""/releases/tag/([^/?#]+)""")

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun extractTagFromRedirectLocation(location: String?): String? {
        if (location.isNullOrBlank()) return null
        return tagFromLocationRegex.find(location)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun currentVersionName(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        info.versionName.orEmpty()
    }.getOrDefault("")

    private fun checkViaLatestRedirect(current: String, ignoredTag: String, silent: Boolean): AvailableUpdate? {
        val conn = (URL(RELEASES_LATEST_WEB).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Snowflake-Android")
        }
        val location = try {
            val code = conn.responseCode
            check(code in 300..399) { "GitHub API 已限流且页面跳转异常 (HTTP $code)" }
            conn.getHeaderField("Location")
        } finally {
            conn.disconnect()
        }
        val tag = extractTagFromRedirectLocation(location)
            ?: error("未能从跳转地址解析最新版本号")
        if (!SemVerComparator.isNewer(tag, current)) return null
        if (silent && tag.equals(ignoredTag, ignoreCase = true)) return null
        val apkName = "Snowflake-$tag-release.apk"
        return AvailableUpdate(
            tagName = tag,
            title = "Snowflake $tag",
            changelog = "当前 GitHub API 触发访问限流，已通过发布页跳转检测到新版本，可点击直接下载或前往浏览器查看更新日志。",
            htmlUrl = "$RELEASES_PAGE_URL/tag/$tag",
            apkName = apkName,
            apkSizeBytes = 0L,
            rawDownloadUrl = "$RELEASES_DOWNLOAD_BASE/$tag/$apkName",
            expectedSha256 = null
        )
    }

    suspend fun checkForUpdate(
        context: Context,
        silent: Boolean
    ): Result<AvailableUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = context.dataStore.data.first()
            val now = System.currentTimeMillis()
            if (silent) {
                val lastCheck = prefs[lastUpdateCheckMsKey] ?: 0L
                if (now - lastCheck < SILENT_CHECK_INTERVAL_MS) return@runCatching null
            }

            val current = currentVersionName(context)
            val ignoredTag = prefs[ignoredUpdateTagKey].orEmpty()

            val conn = (URL(RELEASES_LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Snowflake-Android")
            }
            val (code, body) = try {
                val respCode = conn.responseCode
                val respBody = if (respCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else ""
                respCode to respBody
            } finally {
                conn.disconnect()
            }

            if (code == HttpURLConnection.HTTP_FORBIDDEN) {
                context.dataStore.edit { it[lastUpdateCheckMsKey] = now }
                return@runCatching checkViaLatestRedirect(current, ignoredTag, silent)
            }
            check(code in 200..299) { "检查更新失败 (HTTP $code)" }

            context.dataStore.edit { it[lastUpdateCheckMsKey] = now }

            val release = jsonParser.decodeFromString<GitHubReleaseInfo>(body)
            if (!SemVerComparator.isNewer(release.tagName, current)) {
                return@runCatching null
            }
            if (silent && release.tagName.equals(ignoredTag, ignoreCase = true)) {
                return@runCatching null
            }
            val apkAsset = SemVerComparator.pickApkAsset(release.assets)
            val expectedSha = SemVerComparator.extractSha256FromRelease(
                assetDigest = apkAsset?.digest,
                releaseBody = release.body,
                apkName = apkAsset?.name
            )
            AvailableUpdate(
                tagName = release.tagName,
                title = release.name.ifBlank { release.tagName },
                changelog = release.body.trim(),
                htmlUrl = release.htmlUrl.ifBlank { RELEASES_PAGE_URL },
                apkName = apkAsset?.name,
                apkSizeBytes = apkAsset?.size ?: 0L,
                rawDownloadUrl = apkAsset?.browserDownloadUrl,
                expectedSha256 = expectedSha
            )
        }
    }

    suspend fun ignoreVersion(context: Context, tagName: String) {
        context.dataStore.edit { it[ignoredUpdateTagKey] = tagName }
    }

    suspend fun downloadApk(
        context: Context,
        update: AvailableUpdate,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val rawUrl = update.rawDownloadUrl ?: error("该版本暂无 APK 安装包附件")
            val mirrorPrefix = context.dataStore.data.first()[githubMirrorPrefixKey].orEmpty()
            val finalUrl = SemVerComparator.buildDownloadUrl(rawUrl, mirrorPrefix)

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = (update.apkName ?: "Snowflake-${update.tagName}.apk")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)
            val tempFile = File(updatesDir, "$safeName.part")
            if (tempFile.exists()) tempFile.delete()

            try {
                val conn = (URL(finalUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 25_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Snowflake-Android")
                }
                try {
                    val code = conn.responseCode
                    check(code in 200..299) { "下载失败 (HTTP $code)" }
                    val contentLength = conn.contentLengthLong
                    val totalBytes = if (contentLength > 0L) contentLength else update.apkSizeBytes
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastReported = -1f
                    conn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    if (fraction - lastReported >= 0.01f || fraction >= 1f) {
                                        lastReported = fraction
                                        withContext(Dispatchers.Main) {
                                            onProgress(fraction)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                check(tempFile.isFile && tempFile.length() > 100_000L) { "下载的安装包不完整" }

                // 1) SHA-256 integrity verification (when release provides digest/checksum)
                if (!update.expectedSha256.isNullOrBlank()) {
                    val actualSha = computeFileSha256Hex(tempFile)
                    check(SemVerComparator.matchesExpectedSha256(actualSha, update.expectedSha256)) {
                        "安装包 SHA-256 校验未通过，已自动删除以防被篡改"
                    }
                }

                // 2) Package name & signing certificate SHA-256 consistency verification
                verifyDownloadedApkSignature(context, tempFile)

                if (targetFile.exists()) targetFile.delete()
                check(tempFile.renameTo(targetFile)) { "保存安装包失败" }
                withContext(Dispatchers.Main) {
                    onProgress(1f)
                }
                targetFile
            } catch (t: Throwable) {
                runCatching { if (tempFile.exists()) tempFile.delete() }
                runCatching { if (targetFile.exists()) targetFile.delete() }
                throw t
            }
        }
    }

    private fun verifyDownloadedApkSignature(context: Context, apkFile: File) {
        val pm = context.packageManager
        val installedCerts = readPackageCertSha256Set(pm, context.packageName)
        check(installedCerts.isNotEmpty()) { "无法读取当前应用签名信息，已取消自动安装" }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: error("下载的安装包无法解析或已损坏，已自动删除")

        check(archiveInfo.packageName == context.packageName) {
            "下载的安装包包名不匹配（${archiveInfo.packageName}），已自动删除"
        }

        val downloadedCerts = extractCertSha256Set(archiveInfo)
        check(SemVerComparator.isSigningCertSetTrusted(downloadedCerts, installedCerts)) {
            "安装包签名证书与当前应用不一致，已自动删除以保护账号安全"
        }
    }

    private fun readPackageCertSha256Set(pm: PackageManager, packageName: String): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        }.getOrNull() ?: return emptySet()
        return extractCertSha256Set(info)
    }

    private fun extractCertSha256Set(info: PackageInfo): Set<String> {
        val sigBytesList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            val signers = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signers?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() }.orEmpty()
        }
        return sigBytesList.mapTo(LinkedHashSet()) { bytes -> sha256Hex(bytes) }
    }

    private fun computeFileSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(32 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        check(apkFile.isFile && apkFile.length() > 0L) { "安装包不存在" }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openInBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
