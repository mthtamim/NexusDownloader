package com.mthtamim.nexusdownloader.engines.aria2

import android.content.Context
import com.mthtamim.nexusdownloader.core.data.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Status of one aria2 download (from `aria2.tellStatus`). */
data class Aria2Status(
    val gid: String,
    /** active | waiting | paused | complete | error | removed */
    val status: String,
    val totalLength: Long,
    val completedLength: Long,
    val downloadSpeed: Long,
    val errorCode: String?,
)

/**
 * aria2c client (Phase 1 decision).
 *
 * - Binary: upstream aria2 **1.37.0**, packaged as
 *   `jniLibs/arm64-v8a/libaria2c.so` and executed from
 *   `nativeLibraryDir` — the ONLY path Android 10+ allows (W^X).
 *   The binary itself is NOT in this repo yet; see
 *   `app/src/main/jniLibs/arm64-v8a/README.md` for the SHA-256 pin.
 *   Until it is added, [isBinaryPresent] is false and every call fails
 *   fast with a clear error instead of crashing.
 * - Control: JSON-RPC 2.0 over HTTP to **127.0.0.1:6800 only**, with a
 *   per-install random `--rpc-secret` from DataStore. Never
 *   `--rpc-listen-all`, never log the secret.
 * - License: aria2 is GPLv2; shipping the binary carries GPL conditions
 *   (see app README, Licences). This is not legal advice.
 */
@Singleton
class Aria2cClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttp: OkHttpClient,
    private val settings: SettingsStore,
) {
    companion object {
        const val RPC_PORT = 6800
        const val BINARY_NAME = "libaria2c.so"
        const val EXPECTED_VERSION = "1.37.0"
        private const val RPC_URL = "http://127.0.0.1:6800/jsonrpc"
    }

    private var daemonProcess: Process? = null

    fun binaryPath(): File = File(context.applicationInfo.nativeLibraryDir, BINARY_NAME)

    fun isBinaryPresent(): Boolean = binaryPath().exists()

    /**
     * Runs `<nativeLibraryDir>/libaria2c.so --version` and returns the
     * first output line (e.g. "aria2 version 1.37.0"), or null when the
     * binary is missing or does not start. Phase 1 test #9 uses this.
     */
    suspend fun binaryVersion(): String? = withContext(Dispatchers.IO) {
        if (!isBinaryPresent()) return@withContext null
        runCatching {
            val process = ProcessBuilder(binaryPath().absolutePath, "--version")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                process.destroy()
                return@runCatching null
            }
            process.inputStream.bufferedReader().readLine()?.trim()
        }.getOrNull()
    }

    /** Starts the RPC daemon if needed; returns true once it answers. */
    suspend fun ensureDaemonRunning(downloadDir: File): Boolean = withContext(Dispatchers.IO) {
        if (isDaemonAlive()) return@withContext true
        if (!isBinaryPresent()) return@withContext false
        val secret = settings.getOrCreateRpcSecret()
        downloadDir.mkdirs()
        runCatching {
            // NOTE: the secret appears in this process's argument list.
            // That matches aria2's documented auth model; the daemon only
            // listens on localhost and the secret is never logged.
            daemonProcess = ProcessBuilder(
                binaryPath().absolutePath,
                "--enable-rpc",
                "--rpc-listen-port=$RPC_PORT",
                "--rpc-secret=$secret",
                "--rpc-listen-all=false",
                "--dir=${downloadDir.absolutePath}",
                "--allow-overwrite=true",
            ).redirectErrorStream(true).start()
        }.getOrNull() ?: return@withContext false
        // Wait up to 5s for the RPC socket to answer.
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (isDaemonAlive()) return@withContext true
            Thread.sleep(200)
        }
        false
    }

    fun stopDaemon() {
        daemonProcess?.destroy()
        daemonProcess = null
    }

    /** Adds a download; returns the aria2 gid, or null on failure. */
    suspend fun addUri(url: String, dir: File, fileName: String): String? {
        if (!ensureDaemonRunning(dir)) return null
        val secret = settings.getOrCreateRpcSecret()
        val params = JSONArray()
            .put("token:$secret")
            .put(JSONArray().put(url))
            .put(JSONObject().put("dir", dir.absolutePath).put("out", fileName))
        val result = rpc("aria2.addUri", params) ?: return null
        return result.optString("result", null)
    }

    suspend fun getStatus(gid: String): Aria2Status? {
        val secret = settings.getOrCreateRpcSecret()
        val params = JSONArray()
            .put("token:$secret")
            .put(gid)
            .put(
                JSONArray()
                    .put("gid").put("status").put("totalLength")
                    .put("completedLength").put("downloadSpeed").put("errorCode"),
            )
        val result = rpc("aria2.tellStatus", params) ?: return null
        val obj = result.optJSONObject("result") ?: return null
        return Aria2Status(
            gid = obj.optString("gid", gid),
            status = obj.optString("status", "error"),
            totalLength = obj.optString("totalLength", "0").toLongOrNull() ?: 0L,
            completedLength = obj.optString("completedLength", "0").toLongOrNull() ?: 0L,
            downloadSpeed = obj.optString("downloadSpeed", "0").toLongOrNull() ?: 0L,
            errorCode = obj.optString("errorCode", null),
        )
    }

    /** `aria2.getVersion` — the daemon health check. */
    suspend fun daemonVersion(): String? {
        val secret = settings.getOrCreateRpcSecret()
        val params = JSONArray().put("token:$secret")
        val result = rpc("aria2.getVersion", params) ?: return null
        return result.optJSONObject("result")?.optString("version", null)
    }

    private suspend fun isDaemonAlive(): Boolean =
        withTimeoutOrNull(2_000) { daemonVersion() != null } ?: false

    /** One JSON-RPC 2.0 call. Returns the whole response object, or null
     * on transport failure or an RPC error (error text is never logged
     * with parameters, which could contain a URL). */
    private suspend fun rpc(method: String, params: JSONArray): JSONObject? =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", UUID.randomUUID().toString())
                .put("method", method)
                .put("params", params)
                .toString()
            val request = Request.Builder()
                .url(RPC_URL)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            runCatching {
                okHttp.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val text = response.body?.string() ?: return@runCatching null
                    val json = JSONObject(text)
                    if (json.has("error")) null else json
                }
            }.getOrNull()
        }
}
