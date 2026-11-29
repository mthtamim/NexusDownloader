package com.mthtamim.nexusdownloader.ui.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mthtamim.nexusdownloader.core.data.DownloadRepository
import com.mthtamim.nexusdownloader.core.data.DownloadTask
import com.mthtamim.nexusdownloader.core.data.DownloadTaskDao
import com.mthtamim.nexusdownloader.core.model.DownloadEngine
import com.mthtamim.nexusdownloader.core.model.MediaInfo
import com.mthtamim.nexusdownloader.engines.aria2.Aria2cClient
import com.mthtamim.nexusdownloader.engines.ffmpeg.FFmpegKitWrapper
import com.mthtamim.nexusdownloader.engines.ytdlp.YtDlpAdapter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: DownloadRepository,
    private val dao: DownloadTaskDao,
    private val ytDlp: YtDlpAdapter,
    private val aria2: Aria2cClient,
    private val ffmpeg: FFmpegKitWrapper,
) : ViewModel() {

    val tasks: StateFlow<List<DownloadTask>> =
        dao.getAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var url by mutableStateOf("")
        private set

    /** FFmpeg is a post-processor, never a download engine — not offered. */
    var selectedEngine by mutableStateOf(DownloadEngine.YT_DLP)
        private set

    var analyzeResult by mutableStateOf<MediaInfo?>(null)
        private set

    var selectedFormatId by mutableStateOf<String?>(null)
        private set

    var isAnalyzing by mutableStateOf(false)
        private set

    var analyzeError by mutableStateOf<String?>(null)
        private set

    var diagnostics by mutableStateOf("Loading diagnostics…")
        private set

    init {
        viewModelScope.launch {
            diagnostics = withContext(Dispatchers.IO) {
                // Phone test 29 Nov 2026 showed "unavailable" with no
                // reason, then "unavailable (NoClassDefFoundError)".
                // Show the exception MESSAGE too: it names the missing
                // class (NoClassDefFoundError) or the failing .so
                // (UnsatisfiedLinkError dlopen message). Class.forName
                // first distinguishes "class absent from the APK"
                // (ClassNotFoundException) from "class present but its
                // static init / native load failed".
                val ffmpegVersion = runCatching {
                    Class.forName("com.arthenica.ffmpegkit.FFmpegKitConfig")
                    ffmpeg.ffmpegVersion()
                }.getOrElse { "unavailable (${it.javaClass.simpleName}: ${it.message})" }
                val aria2State = if (aria2.isBinaryPresent()) {
                    "present (${aria2.binaryVersion() ?: "version unknown"})"
                } else {
                    "NOT bundled (see jniLibs README)"
                }
                val ytdlpVersion = runCatching { ytDlp.bundledVersion() }.fold(
                    onSuccess = { it ?: "unknown (no version line in output)" },
                    onFailure = { "unknown (${it.javaClass.simpleName}: ${it.message})" },
                )
                "FFmpeg: $ffmpegVersion • aria2c: $aria2State • yt-dlp bundled: $ytdlpVersion"
            }
        }
    }

    fun onUrlChange(value: String) {
        url = value
    }

    fun onEngineChange(engine: DownloadEngine) {
        selectedEngine = engine
        analyzeResult = null
        selectedFormatId = null
        analyzeError = null
    }

    fun onFormatChange(formatId: String) {
        selectedFormatId = formatId
    }

    fun analyze() {
        val target = url.trim()
        if (target.isBlank() || isAnalyzing) return
        viewModelScope.launch {
            isAnalyzing = true
            analyzeError = null
            analyzeResult = null
            selectedFormatId = null
            try {
                val info = repository.analyze(target)
                analyzeResult = info
                selectedFormatId = info.formats.firstOrNull()?.formatId
            } catch (e: Exception) {
                analyzeError = e.message ?: e.javaClass.simpleName
            } finally {
                isAnalyzing = false
            }
        }
    }

    fun download() {
        val target = url.trim()
        val info = analyzeResult
        if (target.isBlank()) return
        viewModelScope.launch {
            repository.startDownload(
                url = target,
                engine = selectedEngine,
                formatId = selectedFormatId,
                titleHint = info?.title,
                audioOnly = info?.formats?.firstOrNull { it.formatId == selectedFormatId }?.isAudioOnly
                    ?: false,
            )
        }
    }

    fun cancelTask(id: String) {
        viewModelScope.launch { repository.cancelTask(id) }
    }
}
