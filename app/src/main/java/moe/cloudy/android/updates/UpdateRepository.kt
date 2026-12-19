package moe.cloudy.android.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class UpdateInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val size: Long,
    val prerelease: Boolean,
    val publishedAt: String,
)

/**
 * 应用内更新: checks GitHub Releases of the Android release repository,
 * picks the asset for this phone's ABI, downloads the whole APK and hands it
 * to the system installer. Android has no delta updates here; the settings
 * page says so. An empty repository shows "未配置更新源" instead of a fake
 * check.
 */
class UpdateRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun check(repo: String, channel: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val name = repo.trim()
        if (name.isEmpty()) throw UpdateException("未配置更新源（在设置 › 关于中填写 owner/repo）")
        val url = "https://api.github.com/repos/$name/releases?per_page=20"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Cloudy-Android")
            .build()
        val body = try {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw UpdateException(
                        when (res.code) {
                            404 -> "更新仓库 $name 不存在"
                            403 -> "更新检查被 GitHub 限流，请稍后再试"
                            else -> "更新检查失败（${res.code}）"
                        },
                    )
                }
                res.body?.string().orEmpty()
            }
        } catch (e: UpdateException) {
            throw e
        } catch (e: Exception) {
            throw UpdateException("更新检查失败：${e.message ?: "网络连接失败"}", e)
        }
        val releases = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return@withContext null
        val current = currentVersion()
        val abis = Build.SUPPORTED_ABIS.toList()
        val sorted = releases
            .mapNotNull { it as? JsonObject }
            .filter { it["draft"]?.jsonPrimitive?.booleanOrNull != true }
            .filter { release ->
                if (channel == "preview") true else release["prerelease"]?.jsonPrimitive?.booleanOrNull != true
            }
        for (release in sorted) {
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val version = tag.removePrefix("v").removePrefix("V")
            if (version.isEmpty() || compareVersion(version, current) <= 0) continue
            val assets = release["assets"] as? JsonArray ?: continue
            val apk = assets.mapNotNull { it as? JsonObject }
                .filter { it["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true }
                .let { list ->
                    list.firstOrNull { a ->
                        val n = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        abis.any { n.contains(it, ignoreCase = true) }
                    } ?: list.firstOrNull { a ->
                        val n = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        !n.contains("arm64", true) && !n.contains("armeabi", true) &&
                            !n.contains("x86", true) && !n.contains("x64", true)
                    }
                } ?: continue
            return@withContext UpdateInfo(
                tag = tag,
                version = version,
                notes = release["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkUrl = apk["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkName = apk["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                size = apk["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                prerelease = release["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
                publishedAt = release["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
        null
    }

    suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        if (info.apkUrl.isEmpty()) throw UpdateException("这个版本没有可用的 APK")
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val target = File(dir, "cloudy-${info.version}.apk")
        val tmp = File(dir, target.name + ".part")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", "Cloudy-Android").build()
        try {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw UpdateException("下载失败（${res.code}）")
                val body = res.body ?: throw UpdateException("下载失败：没有内容")
                val total = info.size.takeIf { it > 0 } ?: body.contentLength()
                tmp.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var sent = 0L
                        var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            sent += n
                            if (total > 0 && sent - last > 512 * 1024) {
                                last = sent
                                onProgress((sent.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                        onProgress(1f)
                    }
                }
            }
        } catch (e: UpdateException) {
            throw e
        } catch (e: Exception) {
            throw UpdateException("下载失败：${e.message ?: "网络连接中断"}", e)
        }
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) throw UpdateException("下载保存失败")
        }
        target
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }

    private fun currentVersion(): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    private fun compareVersion(a: String, b: String): Int {
        val pa = a.split('-', ' ').first().split('.').mapNotNull { it.toIntOrNull() }
        val pb = b.split('-', ' ').first().split('.').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(pa.size, pb.size, 3)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
