package com.serotonin.imageslider.upload

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Base64
import android.util.Size
import androidx.documentfile.provider.DocumentFile
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.remote.SlideshowRemoteControl
import com.serotonin.imageslider.service.MusicPlaybackService
import com.serotonin.imageslider.service.MusicPlaybackStatus
import com.serotonin.imageslider.domain.model.FolderStatus
import com.serotonin.imageslider.domain.model.MediaType
import com.serotonin.imageslider.control.AppOperations
import com.serotonin.imageslider.control.SlideshowLauncher
import com.serotonin.imageslider.core.util.FamilyAges
import com.serotonin.imageslider.core.util.ScheduleEvaluator
import com.serotonin.imageslider.control.PlaybackMode
import com.serotonin.imageslider.control.PlaybackModeActions
import com.serotonin.imageslider.control.PlaybackModeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import com.serotonin.imageslider.service.RemoteControlService
import com.serotonin.imageslider.backup.SettingsBackupCodec
import com.serotonin.imageslider.scheduler.PlaybackScheduler
import com.serotonin.imageslider.control.AppStatusNotifier
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import java.time.LocalTime
import kotlin.random.Random

data class UploadServerState(
    val running: Boolean = false,
    val starting: Boolean = false,
    val url: String = "",
    val shortUrl: String = "",
    val accessCode: String = "",
    val targetFolder: String = "",
    val uploadedCount: Int = 0,
    val message: String = "사진·영상은 DCIM, 음악은 Music/Serotonin Image Slider에 저장됩니다.",
)

object WirelessPhotoUploadServer {
    private const val PREFS = "wireless_upload"
    private const val FOLDER_URI = "folder_uri_v2"
    private const val TRUSTED_TOKEN = "trusted_browser_token"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(UploadServerState())
    val state: StateFlow<UploadServerState> = mutableState.asStateFlow()
    private val mutableMediaRevision = MutableStateFlow(0)
    val mediaRevision: StateFlow<Int> = mutableMediaRevision.asStateFlow()

    /**
     * 미디어 파일이 늘거나 줄었음을 알린다. 폴더 스캔 캐시가 버려지고 목록이 다시 만들어진다.
     *
     * 업로드·삭제 말고도 휴지통으로 보내거나 되돌릴 때 부른다. 안 부르면 지운 사진이
     * 캐시에 남아 슬라이드쇼에 계속 나온다.
     */
    fun notifyMediaChanged() { mutableMediaRevision.value += 1 }

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var appContext: Context? = null
    private var serverJob: Job? = null
    private var refreshJob: Job? = null
    private var addressRefreshJob: Job? = null
    private var targetFolderId: Long? = null
    private var targetTreeUri: Uri? = null
    private val galleryItems = ConcurrentHashMap<String, GalleryMedia>()
    private val recentUploadHashes = ConcurrentHashMap<String, Long>()
    @Volatile private var nsdManager: NsdManager? = null
    @Volatile private var nsdListener: NsdManager.RegistrationListener? = null

    private data class GalleryMedia(
        val uri: Uri,
        val name: String,
        val mime: String,
        val size: Long,
        val modifiedAt: Long,
        val isVideo: Boolean,
        val isAudio: Boolean,
        val folder: String,
    )

    fun selectFolder(context: Context, uri: Uri) {
        val app = context.applicationContext
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val result = runCatching {
            app.contentResolver.takePersistableUriPermission(uri, flags)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(FOLDER_URI, uri.toString()).apply()
        }
        mutableState.value = mutableState.value.copy(
            message = if (result.isSuccess) "업로드 폴더 권한이 저장되었습니다. 서버 시작을 누르세요." else "폴더 쓰기 권한을 저장하지 못했습니다.",
        )
    }

    fun useDefaultDcim(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(FOLDER_URI).apply()
        mutableState.value = mutableState.value.copy(message = "사진·영상은 DCIM, 음악은 Music/Serotonin Image Slider에 저장됩니다.")
    }

    fun start(context: Context) {
        if (serverSocket != null || mutableState.value.starting) return
        mutableState.value = mutableState.value.copy(starting = true, message = "무선 업로드 서버를 준비하고 있습니다…")
        ContextCompat.startForegroundService(context.applicationContext, Intent(context.applicationContext, RemoteControlService::class.java).setAction(RemoteControlService.ACTION_START))
    }

    internal fun startFromService(context: Context) {
        if (serverSocket != null || serverJob?.isActive == true) return
        appContext = context.applicationContext
        PlaybackModeController.sync(context)
        serverJob = scope.launch { runServer(context.applicationContext) }
    }

    fun stop() {
        stopServer()
        // 서비스를 곧바로 죽이지 않는다.
        // 「태블릿을 재우지 않기」의 wake lock 을 이 서비스가 들고 있어서,
        // 서버를 멈췄다고 함께 내리면 밤사이 절전 방지가 조용히 풀린다.
        // 계속 살릴지 말지는 서비스가 설정을 보고 스스로 정한다.
        appContext?.let {
            it.startService(
                Intent(it, RemoteControlService::class.java).setAction(RemoteControlService.ACTION_SERVER_STOPPED),
            )
        }
        appContext = null
    }

    internal fun stopFromService() {
        stopServer()
        appContext = null
    }

    private fun stopServer() {
        unregisterNetworkService()
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        addressRefreshJob?.cancel()
        addressRefreshJob = null
        mutableState.value = mutableState.value.copy(running = false, starting = false, url = "", shortUrl = "", accessCode = "", message = "무선 업로드가 중지되었습니다.")
    }

    private suspend fun runServer(context: Context) {
        val container = (context as SerotoninApplication).container
        val folders = container.folderRepository.allFolders().first()
        val selectedUri = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(FOLDER_URI, null)?.let(Uri::parse)
        val folder = folders.firstOrNull { it.type == MediaType.PHOTO && it.treeUri == selectedUri?.toString() }
        if (selectedUri != null) {
            val document = DocumentFile.fromTreeUri(context, selectedUri)
            if (folder == null || document == null || !document.canWrite()) {
                mutableState.value = mutableState.value.copy(starting = false, message = "선택한 사용자 폴더의 쓰기 권한이 없습니다. 다른 폴더를 선택해 주세요.")
                return
            }
            targetFolderId = folder.id
            targetTreeUri = selectedUri
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                mutableState.value = mutableState.value.copy(starting = false, message = "이 Android 버전에서는 사용자 폴더를 선택해 주세요.")
                return
            }
            targetFolderId = null
            targetTreeUri = null
        }

        val socket = findAvailableSocket() ?: run {
            mutableState.value = mutableState.value.copy(starting = false, message = "사용 가능한 업로드 포트를 찾지 못했습니다.")
            return
        }
        serverSocket = socket
        val ip = localIpv4Address()
        val code = Random.nextInt(100_000, 1_000_000).toString()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val trustedToken = prefs.getString(TRUSTED_TOKEN, null) ?: UUID.randomUUID().toString().also { prefs.edit().putString(TRUSTED_TOKEN, it).apply() }
        val shortAddress = "http://$ip:${socket.localPort}"
        val address = "$shortAddress/?code=$code"
        val folderName = folder?.displayName ?: "DCIM/Serotonin Image Slider"
        mutableState.value = UploadServerState(true, false, address, shortAddress, code, folderName, 0, "휴대폰은 QR을 스캔하고, PC는 짧은 주소와 접속 코드를 입력하세요.")
        registerNetworkService(context, socket.localPort)
        addressRefreshJob?.cancel()
        addressRefreshJob = scope.launch {
            while (serverSocket === socket && !socket.isClosed) {
                delay(3_000)
                val currentIp = localIpv4Address()
                val currentShort = "http://$currentIp:${socket.localPort}"
                if (currentIp != "127.0.0.1" && mutableState.value.shortUrl != currentShort) {
                    mutableState.value = mutableState.value.copy(
                        shortUrl = currentShort,
                        url = "$currentShort/?code=$code",
                        message = "Wi-Fi 주소가 변경되어 QR과 접속 주소를 자동으로 갱신했습니다.",
                    )
                }
            }
        }

        try {
            while (!socket.isClosed) {
                val client = socket.accept()
                // 브라우저가 연결만 열어 두고 아무것도 보내지 않으면 읽기가 시간 초과된다.
                // 이 예외를 잡지 않으면 코루틴 밖으로 나가 앱 전체가 죽는다.
                // 실제로 SocketTimeoutException 으로 프로세스가 종료돼 음악·예약이 함께 멈춘 적이 있다.
                scope.launch {
                    try {
                        handleClient(context, client, code, trustedToken)
                    } catch (error: Exception) {
                        com.serotonin.imageslider.diagnostics.ErrorLogStore.record("무선 서버 연결 오류", error.message.orEmpty(), error)
                    } finally {
                        runCatching { client.close() }
                    }
                }
            }
        } catch (error: Exception) {
            if (serverSocket === socket) {
                com.serotonin.imageslider.diagnostics.ErrorLogStore.record("무선 서버 오류", error.message.orEmpty(), error)
                mutableState.value = mutableState.value.copy(running = false, starting = false, message = "무선 업로드 서버가 중지되었습니다.")
            }
        } finally {
            if (serverSocket === socket) {
                addressRefreshJob?.cancel()
                addressRefreshJob = null
            }
            runCatching { socket.close() }
            if (serverSocket === socket) serverSocket = null
        }
    }

    private fun findAvailableSocket(): ServerSocket? {
        for (port in 8080..8090) {
            val socket = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
            }.getOrNull()
            if (socket != null) return socket
        }
        return null
    }

    private fun localIpv4Address(): String {
        val addresses = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && it.isSiteLocalAddress }
        }.getOrDefault(emptyList())
        return addresses.firstOrNull { it.hostAddress?.startsWith("192.168.") == true || it.hostAddress?.startsWith("10.") == true }
            ?.hostAddress ?: addresses.firstOrNull()?.hostAddress ?: "127.0.0.1"
    }

    private fun handleClient(context: Context, client: Socket, code: String, trustedToken: String) {
        client.use { socket ->
            socket.soTimeout = 120_000
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return respond(output, 400, "text/plain; charset=utf-8", "잘못된 요청입니다.")
            val method = parts[0]
            val target = parts[1]
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readHttpLine(input) ?: return
                if (line.isEmpty()) break
                val separator = line.indexOf(':')
                if (separator > 0) headers[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
            }
            val codeAuthorized = target.substringAfter('?', "").split('&').any { it == "code=$code" }
            val trustedAuthorized = headers["cookie"].orEmpty().split(';').any { it.trim() == "serotonin_trusted=$trustedToken" }
            val authorized = codeAuthorized || trustedAuthorized
            when {
                method == "GET" && target.substringBefore('?') == "/" && !authorized -> respond(output, 200, "text/html; charset=utf-8", loginPage())
                method == "GET" && target.substringBefore('?') == "/" && codeAuthorized -> respond(output, 200, "text/html; charset=utf-8", uploadPage(code), mapOf("Set-Cookie" to "serotonin_trusted=$trustedToken; Max-Age=31536000; Path=/; SameSite=Strict"))
                method == "GET" && target.substringBefore('?') == "/" -> respond(output, 200, "text/html; charset=utf-8", uploadPage(code))
                method == "GET" && target.substringBefore('?') == "/library" && authorized -> respond(output, 200, "text/html; charset=utf-8", libraryPage(code, queryParameter(target, "type") == "music"))
                method == "GET" && target.substringBefore('?') == "/settings" && authorized -> respond(output, 200, "text/html; charset=utf-8", remoteSettingsPage(code))
                method == "GET" && target.substringBefore('?') == "/api/status" && authorized -> respond(output, 200, "application/json", remoteStatusJson())
                method == "GET" && target.substringBefore('?') == "/api/settings" && authorized -> respond(output, 200, "application/json; charset=utf-8", settingsJson(context))
                method == "POST" && target.substringBefore('?') == "/api/settings" && authorized -> saveRemoteSettings(context, input, output, headers)
                method == "GET" && target.substringBefore('?') == "/api/trash" && authorized -> respond(output, 200, "application/json; charset=utf-8", trashJson(context))
                method == "POST" && target.substringBefore('?') == "/api/trash" && authorized -> trashAction(context, output, headers["x-trash-action"], headers["x-trash-id"])
                method == "GET" && target.substringBefore('?') == "/api/gallery" && authorized -> respond(output, 200, "application/json; charset=utf-8", libraryJson(context, MediaType.PHOTO))
                method == "GET" && target.substringBefore('?') == "/api/library" && authorized -> respond(output, 200, "application/json; charset=utf-8", libraryJson(context, if (queryParameter(target, "type") == "music") MediaType.MUSIC else MediaType.PHOTO))
                method == "GET" && target.substringBefore('?') == "/thumbnail" && authorized -> serveThumbnail(context, output, queryParameter(target, "id"))
                method == "GET" && target.substringBefore('?') == "/media" && authorized -> serveMedia(context, output, queryParameter(target, "id"), queryParameter(target, "download") == "1")
                method == "GET" && target.substringBefore('?') == "/api/media-info" && authorized -> respond(output, 200, "application/json; charset=utf-8", mediaInfoJson(context, queryParameter(target, "id")))
                method == "POST" && target.substringBefore('?') == "/api/delete" && authorized -> deleteLibraryItem(context, output, headers["x-media-id"])
                method == "POST" && target.substringBefore('?') == "/api/delete-all" && authorized -> deleteAllLibraryItems(context, output, if (headers["x-media-type"] == "music") MediaType.MUSIC else MediaType.PHOTO, headers["x-confirm"])
                method == "POST" && target.substringBefore('?') == "/api/action" && authorized -> {
                    handleRemoteAction(context, headers["x-action"].orEmpty())
                    respond(output, 200, "application/json", "{\"ok\":true}")
                }
                method == "POST" && target.substringBefore('?') == "/upload" && authorized && AppOperations.enabled.value -> receiveUpload(context, input, output, headers)
                method == "POST" && target.substringBefore('?') == "/upload" && authorized -> respond(output, 423, "application/json", "{\"error\":\"모든 기능이 중지되어 있습니다. 먼저 원격에서 다시 시작해 주세요.\"}")
                method == "POST" && target.substringBefore('?') == "/upload" -> respond(output, 403, "application/json", "{\"error\":\"접속 코드가 올바르지 않습니다.\"}")
                else -> respond(output, 404, "text/plain; charset=utf-8", "페이지를 찾을 수 없습니다.")
            }
        }
    }

    private fun receiveUpload(context: Context, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        val length = headers["content-length"]?.toLongOrNull() ?: return respond(output, 411, "application/json", "{\"error\":\"파일 크기를 확인할 수 없습니다.\"}")
        if (length < 1) return respond(output, 400, "application/json", "{\"error\":\"빈 파일은 업로드할 수 없습니다.\"}")
        val rawName = headers["x-filename"]?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.orEmpty()
        val safeName = sanitizeFileName(rawName)
        val relativePath = headers["x-relative-path"]?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
            ?.split('/', '\\')?.dropLast(1)?.map(::sanitizeFolderName)?.filter { it.isNotBlank() }.orEmpty()
        val mime = headers["x-mime"]?.takeIf { it.startsWith("image/") || it.startsWith("video/") || it.startsWith("audio/") } ?: mimeFor(safeName)
        if (safeName.isBlank() || mime == null) return respond(output, 415, "application/json", "{\"error\":\"지원하는 사진·영상·음악 파일만 업로드할 수 있습니다.\"}")
        val isAudio = mime.startsWith("audio/")
        val tree = if (isAudio) null else targetTreeUri?.let { DocumentFile.fromTreeUri(context, it) }
        val destinationTree = tree?.let { ensureSubfolders(it, relativePath) }
        val finalName = if (destinationTree != null) uniqueName(destinationTree, safeName) else safeName
        val fileUri = if (destinationTree != null) {
            destinationTree.createFile(mime, finalName)?.uri
        } else {
            val collection = when {
                isAudio -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                val subfolder = relativePath.joinToString("/")
                val baseFolder = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DCIM
                val destination = "$baseFolder/Serotonin Image Slider" + if (subfolder.isBlank()) "" else "/$subfolder"
                put(MediaStore.MediaColumns.RELATIVE_PATH, destination)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            context.contentResolver.insert(collection, values)
        } ?: return respond(output, 500, "application/json", "{\"error\":\"미디어 파일을 만들지 못했습니다.\"}")
        val uploadedHash = runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openOutputStream(fileUri, "w")!!.use { destination ->
                DigestOutputStream(destination, digest).use { hashingOutput -> copyExactly(input, hashingOutput, length) }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
        if (uploadedHash == null) {
            runCatching { context.contentResolver.delete(fileUri, null, null) }
            return respond(output, 500, "application/json", "{\"error\":\"사진 저장 중 오류가 발생했습니다.\"}")
        }
        val mediaType = if (isAudio) MediaType.MUSIC else MediaType.PHOTO
        val duplicate = recentUploadHashes.containsKey(uploadedHash) || hasMatchingContent(context, mediaType, length, uploadedHash, fileUri)
        if (duplicate) {
            deleteMediaUri(context, fileUri)
            mutableState.value = mutableState.value.copy(message = "$safeName 중복 파일 제외")
            return respond(output, 200, "application/json; charset=utf-8", "{\"ok\":true,\"duplicate\":true,\"name\":\"${jsonEscape(safeName)}\"}")
        }
        if (tree == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.update(fileUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
        recentUploadHashes[uploadedHash] = System.currentTimeMillis()
        if (recentUploadHashes.size > 4_096) {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1_000L
            recentUploadHashes.entries.removeIf { it.value < cutoff }
        }
        val count = mutableState.value.uploadedCount + 1
        mutableState.value = mutableState.value.copy(uploadedCount = count, message = "$finalName 업로드 완료")
        mutableMediaRevision.value += 1
        if (isAudio && MusicPlaybackStatus.state.value.isPlaying) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_REFRESH_LIBRARY)
        scheduleFolderRefresh(context)
        respond(output, 200, "application/json", "{\"ok\":true,\"name\":\"${jsonEscape(finalName)}\"}")
    }

    private fun hasMatchingContent(context: Context, type: MediaType, size: Long, hash: String, excludeUri: Uri): Boolean {
        val records = runCatching {
            val container = (context.applicationContext as SerotoninApplication).container
            kotlinx.coroutines.runBlocking { container.mediaRepository.items(type) }
        }.getOrDefault(emptyList())
        return records.asSequence()
            .filter { it.size == size && it.uri != excludeUri.toString() }
            .any { record ->
                val uri = runCatching { Uri.parse(record.uri) }.getOrNull() ?: return@any false
                contentHash(context, uri) == hash
            }
    }

    private fun contentHash(context: Context, uri: Uri): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.use { source ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        } ?: return@runCatching null
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun scheduleFolderRefresh(context: Context) {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(1_500)
            targetFolderId?.let { (context as SerotoninApplication).container.folderRepository.refresh(it) }
        }
    }

    private fun readHttpLine(input: InputStream): String? {
        val bytes = ByteArrayOutputStream()
        while (bytes.size() < 16_384) {
            val value = input.read()
            if (value == -1) return if (bytes.size() == 0) null else bytes.toString(StandardCharsets.UTF_8.name())
            if (value == '\n'.code) break
            if (value != '\r'.code) bytes.write(value)
        }
        return bytes.toString(StandardCharsets.UTF_8.name())
    }

    private fun copyExactly(input: InputStream, output: OutputStream, expected: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = expected
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) error("업로드가 중간에 종료되었습니다.")
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun readExactly(input: InputStream, expected: Int): ByteArray {
        val output = ByteArrayOutputStream(expected)
        copyExactly(input, output, expected.toLong())
        return output.toByteArray()
    }

    private fun settingsJson(context: Context): String = runCatching {
        val repository = (context.applicationContext as SerotoninApplication).container.settingsRepository
        kotlinx.coroutines.runBlocking { SettingsBackupCodec.encode(repository.settings.first()) }
    }.getOrElse { "{\"error\":\"설정을 읽지 못했습니다.\"}" }

    private fun saveRemoteSettings(context: Context, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        val length = headers["content-length"]?.toIntOrNull()
            ?: return respond(output, 411, "application/json", "{\"error\":\"설정 크기를 확인할 수 없습니다.\"}")
        if (length !in 2..262_144) return respond(output, 413, "application/json", "{\"error\":\"설정 데이터가 너무 큽니다.\"}")
        val result = runCatching {
            val app = context.applicationContext as SerotoninApplication
            val repository = app.container.settingsRepository
            val body = String(readExactly(input, length), StandardCharsets.UTF_8)
            kotlinx.coroutines.runBlocking {
                val current = repository.settings.first()
                // 웹에서 온 가족 목록은 앱의 파서로 한 번 되걸러 낸다.
                // 인원 수·이름 길이·날짜 형식이 여기서 정리되므로 태블릿 화면과 어긋나지 않는다.
                val decoded = SettingsBackupCodec.decode(body, current)
                // decode 는 이름 길이를 줄이지 않으므로 sanitizeName 을 따로 걸어 준다.
                val updated = decoded.copy(
                    familyMembers = FamilyAges.encode(
                        FamilyAges.decode(decoded.familyMembers)
                            .map { it.copy(name = FamilyAges.sanitizeName(it.name)) }
                    ),
                    // 시간대별 음량도 같은 이유로 앱의 파서를 한 번 태운다.
                    // 망가진 시각이나 범위를 벗어난 값이 그대로 저장되지 않게 하려는 것이다.
                    musicVolumeSchedule = com.serotonin.imageslider.core.util.VolumeSchedule.encode(
                        com.serotonin.imageslider.core.util.VolumeSchedule.parse(decoded.musicVolumeSchedule)
                    ),
                )
                repository.update(updated)
                PlaybackScheduler(app).schedule(updated)
                if (updated.operationsEnabled) AppStatusNotifier.show(app, updated)
            }
        }
        if (result.isSuccess) respond(output, 200, "application/json; charset=utf-8", "{\"ok\":true}")
        else respond(output, 400, "application/json; charset=utf-8", "{\"error\":\"${jsonEscape(result.exceptionOrNull()?.message ?: "설정을 저장하지 못했습니다.")}\"}")
    }

    private fun trashJson(context: Context): String {
        val items = runCatching { com.serotonin.imageslider.media.MediaTrash.list(context) }.getOrDefault(emptyList())
        val entries = items.joinToString(",") { item ->
            val kind = when {
                item.type == MediaType.MUSIC -> "음악"
                item.isVideo -> "영상"
                else -> "사진"
            }
            """{"id":"${jsonEscape(item.id)}","name":"${jsonEscape(item.name)}","kind":"$kind","deletedAt":"${jsonEscape(item.deletedAtText)}","size":${item.size}}"""
        }
        return """{"items":[$entries]}"""
    }

    /** 웹에서 휴지통을 되돌리거나 완전히 지운다. 되돌리면 재생목록도 다시 읽게 한다. */
    private fun trashAction(context: Context, output: OutputStream, action: String?, id: String?) {
        if (id.isNullOrBlank()) return respond(output, 400, "application/json; charset=utf-8", "{\"error\":\"항목을 지정하지 않았습니다.\"}")
        when (action) {
            "restore" -> {
                val result = com.serotonin.imageslider.media.MediaTrash.restore(context, id)
                if (result.isFailure) {
                    return respond(output, 409, "application/json; charset=utf-8", "{\"error\":\"${jsonEscape(result.exceptionOrNull()?.message ?: "되돌리지 못했습니다.")}\"}")
                }
                notifyMediaChanged()
            }
            "delete" -> com.serotonin.imageslider.media.MediaTrash.deleteForever(context, id)
            else -> return respond(output, 400, "application/json; charset=utf-8", "{\"error\":\"알 수 없는 요청입니다.\"}")
        }
        respond(output, 200, "application/json; charset=utf-8", "{\"ok\":true}")
    }

    private fun respond(output: OutputStream, status: Int, contentType: String, body: String, extraHeaders: Map<String, String> = emptyMap()) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; 409 -> "Conflict"; 411 -> "Length Required"; 413 -> "Payload Too Large"; 415 -> "Unsupported Media Type"; else -> "Server Error" }
        val additional = extraHeaders.entries.joinToString("") { (name, value) -> "$name: $value\r\n" }
        output.write("HTTP/1.1 $status $reason\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\n${additional}\r\n".toByteArray(StandardCharsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    private fun libraryJson(context: Context, type: MediaType): String {
        val records = runCatching {
            val container = (context.applicationContext as SerotoninApplication).container
            kotlinx.coroutines.runBlocking { container.mediaRepository.items(type) }
        }.getOrDefault(emptyList())
        galleryItems.entries.removeIf { (_, item) -> item.isAudio == (type == MediaType.MUSIC) }
        val jsonItems = records.mapNotNull { record ->
            val uri = runCatching { Uri.parse(record.uri) }.getOrNull() ?: return@mapNotNull null
            val mime = record.mimeType ?: context.contentResolver.getType(uri) ?: mimeFor(record.displayName) ?: return@mapNotNull null
            val accepted = if (type == MediaType.MUSIC) mime.startsWith("audio/") else mime.startsWith("image/") || mime.startsWith("video/")
            if (!accepted) return@mapNotNull null
            val token = Base64.encodeToString(record.uri.toByteArray(StandardCharsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val folder = mediaFolder(context, uri, type)
            val item = GalleryMedia(uri, record.displayName, mime, record.size, record.modifiedAt, mime.startsWith("video/"), mime.startsWith("audio/"), folder)
            galleryItems[token] = item
            "{\"id\":\"$token\",\"name\":\"${jsonEscape(item.name)}\",\"mime\":\"${jsonEscape(item.mime)}\",\"size\":${item.size},\"modifiedAt\":${item.modifiedAt},\"video\":${item.isVideo},\"audio\":${item.isAudio},\"folder\":\"${jsonEscape(item.folder)}\"}"
        }
        return "{\"count\":${jsonItems.size},\"items\":[${jsonItems.joinToString(",")}] }"
    }

    private fun mediaFolder(context: Context, uri: Uri, type: MediaType): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.authority == MediaStore.AUTHORITY) {
            val path = runCatching {
                context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()?.trim('/')
            if (!path.isNullOrBlank()) return path
        }
        val documentId = uri.lastPathSegment?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.orEmpty()
        val parent = documentId.substringAfter(':', documentId).substringBeforeLast('/', "").trim('/')
        return parent.ifBlank { if (type == MediaType.MUSIC) "음악 폴더" else "사진·영상 폴더" }
    }

    private fun deleteLibraryItem(context: Context, output: OutputStream, token: String?) {
        val item = token?.let(galleryItems::get)
            ?: return respond(output, 404, "application/json; charset=utf-8", "{\"error\":\"목록을 새로고침한 뒤 다시 시도해 주세요.\"}")
        val deleted = deleteMediaUri(context, item.uri)
        if (!deleted) return respond(output, 409, "application/json; charset=utf-8", "{\"error\":\"이 파일의 삭제 권한이 없습니다. 태블릿에서 해당 폴더의 쓰기 권한을 허용해 주세요.\"}")
        galleryItems.remove(token)
        recentUploadHashes.clear()
        mutableMediaRevision.value += 1
        if (item.isAudio) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_REFRESH_LIBRARY)
        scheduleFolderRefresh(context)
        respond(output, 200, "application/json; charset=utf-8", "{\"ok\":true,\"name\":\"${jsonEscape(item.name)}\"}")
    }

    private fun deleteAllLibraryItems(context: Context, output: OutputStream, type: MediaType, confirmation: String?) {
        if (confirmation != "DELETE_ALL_CONFIRMED") return respond(output, 403, "application/json; charset=utf-8", "{\"error\":\"전체 삭제 확인이 필요합니다.\"}")
        libraryJson(context, type)
        val targets = galleryItems.entries.filter { (_, item) -> item.isAudio == (type == MediaType.MUSIC) }
        var deleted = 0
        var failed = 0
        targets.forEach { (token, item) ->
            if (deleteMediaUri(context, item.uri)) {
                galleryItems.remove(token)
                deleted++
            } else failed++
        }
        if (deleted > 0) {
            recentUploadHashes.clear()
            mutableMediaRevision.value += 1
            if (type == MediaType.MUSIC) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_REFRESH_LIBRARY)
            scheduleFolderRefresh(context)
        }
        respond(output, 200, "application/json; charset=utf-8", "{\"ok\":true,\"deleted\":$deleted,\"failed\":$failed}")
    }

    private fun deleteMediaUri(context: Context, uri: Uri): Boolean {
        if (uri.scheme == "file") return uri.path?.let { runCatching { File(it).delete() }.getOrDefault(false) } ?: false
        if (DocumentsContract.isDocumentUri(context, uri)) {
            val documentDeleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
            if (documentDeleted) return true
            val wrapperDeleted = runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
            if (wrapperDeleted) return true
        }
        return runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    private fun serveThumbnail(context: Context, output: OutputStream, token: String?) {
        val item = token?.let(galleryItems::get) ?: return respond(output, 404, "text/plain; charset=utf-8", "사진을 찾을 수 없습니다. 갤러리를 새로고침해 주세요.")
        val bytes = runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(item.uri, Size(480, 360), null)
            } else null
            bitmap?.let { image -> ByteArrayOutputStream().use { buffer -> image.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, buffer); buffer.toByteArray() } }
        }.getOrNull() ?: return respond(output, 404, "text/plain; charset=utf-8", "미리보기를 만들 수 없습니다.")
        respondBytes(output, 200, "image/jpeg", bytes, "private, max-age=300")
    }

    private fun serveMedia(context: Context, output: OutputStream, token: String?, download: Boolean) {
        val item = token?.let(galleryItems::get) ?: return respond(output, 404, "text/plain; charset=utf-8", "사진을 찾을 수 없습니다. 갤러리를 새로고침해 주세요.")
        val stream = runCatching { context.contentResolver.openInputStream(item.uri) }.getOrNull()
            ?: return respond(output, 404, "text/plain; charset=utf-8", "원본 파일을 열 수 없습니다.")
        val length = runCatching { context.contentResolver.openAssetFileDescriptor(item.uri, "r")?.use { it.length } }.getOrNull() ?: -1L
        stream.use {
            val disposition = if (download) "attachment" else "inline"
            val safeHeaderName = item.name.replace(Regex("[\\r\\n\\\"]"), "_")
            val lengthHeader = if (length >= 0) "Content-Length: $length\r\n" else ""
            output.write("HTTP/1.1 200 OK\r\nContent-Type: ${item.mime}\r\n${lengthHeader}Content-Disposition: $disposition; filename=\"$safeHeaderName\"\r\nConnection: close\r\nCache-Control: private, max-age=60\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
            it.copyTo(output, 64 * 1024)
            output.flush()
        }
    }

    private fun mediaInfoJson(context: Context, token: String?): String {
        val item = token?.let(galleryItems::get) ?: return "{\"error\":\"not_found\"}"
        return runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, item.uri, null)
                val tracks = (0 until extractor.trackCount).map { index ->
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    val codec = if (Build.VERSION.SDK_INT >= 29 && format.containsKey(MediaFormat.KEY_CODECS_STRING)) format.getString(MediaFormat.KEY_CODECS_STRING).orEmpty() else ""
                    val width = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                    val height = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                    "{\"mime\":\"${jsonEscape(mime)}\",\"codec\":\"${jsonEscape(codec)}\",\"width\":$width,\"height\":$height}"
                }
                "{\"name\":\"${jsonEscape(item.name)}\",\"tracks\":[${tracks.joinToString(",")}] }"
            } finally { extractor.release() }
        }.getOrElse { error -> "{\"name\":\"${jsonEscape(item.name)}\",\"error\":\"${jsonEscape(error.message.orEmpty())}\"}" }
    }

    private fun respondBytes(output: OutputStream, status: Int, contentType: String, bytes: ByteArray, cacheControl: String) {
        output.write("HTTP/1.1 $status OK\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: $cacheControl\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    private fun queryParameter(target: String, name: String): String? = target.substringAfter('?', "")
        .split('&').firstOrNull { it.substringBefore('=') == name }?.substringAfter('=', "")
        ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }

    private fun registerNetworkService(context: Context, port: Int) {
        unregisterNetworkService()
        val manager = context.getSystemService(NsdManager::class.java)
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        val info = NsdServiceInfo().apply { serviceName = "Serotonin Gallery"; serviceType = "_http._tcp."; setPort(port) }
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onSuccess { nsdManager = manager; nsdListener = listener }
    }

    private fun unregisterNetworkService() {
        val manager = nsdManager
        val listener = nsdListener
        if (manager != null && listener != null) runCatching { manager.unregisterService(listener) }
        nsdManager = null
        nsdListener = null
    }

    private fun sanitizeFileName(name: String): String = name.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[^가-힣A-Za-z0-9._() -]"), "_").trim().take(120)

    private fun sanitizeFolderName(name: String): String = name
        .replace(Regex("[^가-힣A-Za-z0-9._() -]"), "_").trim().trim('.').take(80)

    private fun ensureSubfolders(root: DocumentFile, path: List<String>): DocumentFile? {
        var current = root
        for (segment in path) {
            current = current.findFile(segment)?.takeIf { it.isDirectory } ?: current.createDirectory(segment) ?: return null
        }
        return current
    }

    private fun mimeFor(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        "avif" -> "image/avif"
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg", "oga", "opus" -> "audio/ogg"
        "wma" -> "audio/x-ms-wma"
        else -> null
    }

    private fun remoteStatusJson(): String {
        val s = SlideshowRemoteControl.status.value
        val music = MusicPlaybackStatus.state.value
        return "{\"operationsEnabled\":${AppOperations.enabled.value},\"playbackMode\":\"${PlaybackModeController.mode.value.name}\",\"running\":${s.running},\"title\":\"${jsonEscape(s.title)}\",\"index\":${s.index},\"total\":${s.total},\"paused\":${s.paused},\"video\":${s.isVideo},\"musicPlaying\":${music.isPlaying},\"musicTitle\":\"${jsonEscape(music.title)}\"}"
    }

    private fun handleRemoteAction(context: Context, action: String) {
        when (action) {
            "restart" -> scope.launch {
                AppOperations.setEnabled(context, true)
                delay(450)
                returnToSchedule(context)
            }
            "start" -> PlaybackModeActions.forceRun(context)
            "stop" -> PlaybackModeActions.forceStop(context)
            "rules" -> scope.launch { returnToSchedule(context) }
            "music_play" -> if (AppOperations.enabled.value) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PLAY)
            "music_stop" -> MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP)
            "shutdown" -> AppOperations.setEnabledAsync(context, false)
            else -> SlideshowRemoteControl.command(action)
        }
    }

    private suspend fun returnToSchedule(context: Context) = PlaybackModeActions.followSchedule(context)

    private fun uniqueName(folder: DocumentFile, requested: String): String {
        if (folder.findFile(requested) == null) return requested
        val extension = requested.substringAfterLast('.', "").let { if (it.isBlank()) "" else ".$it" }
        val base = if (extension.isBlank()) requested else requested.dropLast(extension.length)
        var index = 2
        while (folder.findFile("$base ($index)$extension") != null) index++
        return "$base ($index)$extension"
    }

    private fun jsonEscape(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")

    private fun loginPage() = """
        <!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>세로토닌 연결</title>
        <style>body{font-family:system-ui,sans-serif;background:linear-gradient(145deg,#eeeafd,#edf7fc,#fff1f8);color:#322f48;display:grid;place-items:center;min-height:100vh;margin:0;padding:20px;box-sizing:border-box}main{background:#ffffffdd;padding:32px;border:1px solid #fff;border-radius:28px;box-shadow:0 18px 60px #665f9922;max-width:460px;width:100%;box-sizing:border-box}h1{margin-top:0}input{width:100%;box-sizing:border-box;padding:18px;text-align:center;font-size:1.5rem;letter-spacing:.3em;border:2px solid #d4cee8;border-radius:16px}button{width:100%;padding:17px;margin-top:14px;border:0;border-radius:16px;background:#716aa6;color:white;font-size:1.05rem;font-weight:750}</style></head>
        <body><main><h1>태블릿에 연결</h1><p>태블릿 화면에 표시된 6자리 접속 코드를 입력하세요.</p><input id="code" inputmode="numeric" maxlength="6" placeholder="000000"><button onclick="location.href='/?code='+document.getElementById('code').value">사진 앨범 열기</button><p style="color:#6f6a7b;font-size:.9rem">한 번 연결한 기기는 1년 동안 신뢰 기기로 기억되어 서버가 다시 시작되어도 코드를 다시 입력하지 않습니다.</p></main></body></html>
    """.trimIndent()

    private fun uploadPage(code: String) = """
        <!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>세로토닌 미디어 관리</title><style>
        *{box-sizing:border-box}body{font-family:system-ui,sans-serif;background:linear-gradient(145deg,#eeeafd,#edf7fc,#fff1f8);color:#322f48;max-width:900px;margin:0 auto;padding:22px}main{background:#ffffffdf;border:1px solid #fff;border-radius:30px;padding:30px;box-shadow:0 18px 60px #665f9922}h1{margin-top:0}.hint{color:#6f6a7b;line-height:1.55}.library{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin:22px 0}.library a{display:flex;min-height:110px;align-items:center;justify-content:center;text-align:center;text-decoration:none;background:#edeafb;color:#504a78;padding:20px;border-radius:20px;font-size:1.08rem;font-weight:800}.panel{background:#f7f5fcaa;padding:20px;border-radius:22px;margin:18px 0}.panel h2{margin:0 0 8px}.pickers{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:20px 0}.picker{display:flex;min-height:112px;align-items:center;justify-content:center;text-align:center;padding:18px;border:2px dashed #a29bc8;border-radius:20px;background:#f5f2fc;font-size:1.03rem;cursor:pointer}.picker input{display:none}button{width:100%;padding:17px;border:0;border-radius:16px;background:#716aa6;color:white;font-size:1rem;font-weight:750;box-shadow:0 8px 18px #716aa633;transition:transform .12s,box-shadow .12s,filter .12s}button:active,button.pressed{transform:scale(.94);filter:brightness(.88);box-shadow:inset 0 3px 8px #302b5966!important}button:disabled{opacity:.5}.danger{margin-top:10px;background:#f7e6ef;color:#8b4569;box-shadow:none}.danger:disabled{display:none}#status{white-space:pre-wrap;margin-top:16px;line-height:1.6;padding:14px;border-radius:14px;background:#f3f1f8}#now{padding:15px;border-radius:16px;background:#fff;border:2px solid #ddd6f0;font-weight:800;line-height:1.55}#modeBadge{display:inline-block;margin-top:8px;padding:7px 12px;border-radius:99px;background:#e8e4f6;color:#514a7b;font-size:.9rem}#controls{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:12px}#controls button{padding:13px;box-shadow:none}.activeCommand{outline:4px solid #8fd0b4;outline-offset:2px;background:#4f8f75!important;box-shadow:0 0 0 7px #8fd0b433!important}@media(max-width:540px){body{padding:10px}main{padding:18px;border-radius:22px}.library,.pickers{grid-template-columns:1fr}.library a{min-height:82px}}
        </style></head><body><main><h1>세로토닌 미디어</h1><p class="hint">첫 화면에서는 파일 목록을 불러오지 않아 빠르게 열립니다. 아래 관리 버튼은 모두 새 창으로 열리므로, 업로드하는 중에 눌러도 전송이 끊기지 않습니다.</p>
        <div class="library"><a target="_blank" href="/library?type=visual&amp;code=$code">🖼️<br>보유 사진·영상 보기·삭제</a><a target="_blank" href="/library?type=music&amp;code=$code">🎵<br>보유 음악 보기·삭제</a><a target="_blank" href="/settings?code=$code">⚙️<br>프로그램 옵션 설정</a></div>
        <section class="panel"><h2>사진·영상·음악 무선 업로드</h2><p class="hint">파일이나 폴더 전체를 선택할 수 있습니다. 사진·영상은 DCIM, 음악은 Music/Serotonin Image Slider에 저장됩니다.</p>
        <div class="pickers"><label class="picker">🎞️<br><strong>사진·영상 선택</strong><input id="files" type="file" accept="image/*,video/*" multiple></label><label class="picker">📁<br><strong>사진·영상 폴더</strong><input id="folder" type="file" accept="image/*,video/*" webkitdirectory directory multiple></label><label class="picker">🎵<br><strong>음악 선택</strong><input id="music" type="file" accept="audio/*,.mp3,.m4a,.aac,.flac,.wav,.ogg,.opus,.wma" multiple></label><label class="picker">🎼<br><strong>음악 폴더</strong><input id="musicFolder" type="file" accept="audio/*,.mp3,.m4a,.aac,.flac,.wav,.ogg,.opus,.wma" webkitdirectory directory multiple></label></div><button id="send">선택 항목 업로드</button><button id="cancel" class="danger" disabled>업로드 중지</button><div id="status">사진·영상·음악 또는 폴더를 선택해 주세요.</div></section>
        <section class="panel"><h2>슬라이드쇼 리모컨</h2><div id="now">상태 확인 중…</div><div id="modeBadge">시간표 확인 중…</div><div id="controls"><button id="forceStart" onclick="confirmMode('start',this)">▶ 수동 재생</button><button onclick="act('previous',this)">이전</button><button onclick="act('toggle',this)">재생/일시정지</button><button onclick="act('next',this)">다음</button><button onclick="act('hide',this)">숨기기</button><button onclick="act('music_play',this)">음악 재생</button><button onclick="act('music_stop',this)">음악 정지</button><button id="forceStop" onclick="confirmMode('stop',this)">■ 수동 정지</button><button id="rules" onclick="confirmMode('rules',this)">⏰ 자동 운영으로 전환</button></div><p class="hint">수동 재생·수동 정지는 예약 시간표를 적용하지 않으며, 직접 해제하실 때까지 유지됩니다. 시간표대로 운영하시려면 &lsquo;자동 운영으로 전환&rsquo;을 눌러 주십시오.</p><button id="power" class="danger" onclick="toggleOperations()">태블릿의 모든 기능 종료</button><p id="powerHint" class="hint">종료 후에도 이 연결에서 다시 시작할 수 있습니다.</p></section></main>
        <script>
        const files=document.getElementById('files'),folder=document.getElementById('folder'),music=document.getElementById('music'),musicFolder=document.getElementById('musicFolder'),send=document.getElementById('send'),cancel=document.getElementById('cancel'),status=document.getElementById('status');let selected=[],current=null,stopped=false,uploading=false,operationsEnabled=true;
        function selectedFiles(list,kind){const photo=/\.(jpg|jpeg|png|webp|gif|bmp|heic|heif|avif|mp4|m4v|mkv|webm|mov|3gp)$/i,audio=/\.(mp3|m4a|aac|flac|wav|ogg|oga|opus|wma)$/i;selected=Array.from(list).filter(f=>kind==='music'?(f.type.startsWith('audio/')||audio.test(f.name)):(f.type.startsWith('image/')||f.type.startsWith('video/')||photo.test(f.name)));status.textContent=selected.length+'개의 '+(kind==='music'?'음악':'사진·영상')+' 파일이 선택되었습니다.'}
        files.onchange=()=>selectedFiles(files.files,'photo');folder.onchange=()=>selectedFiles(folder.files,'photo');music.onchange=()=>selectedFiles(music.files,'music');musicFolder.onchange=()=>selectedFiles(musicFolder.files,'music');
        function uploadOne(file,index,total){return new Promise((resolve,reject)=>{const xhr=new XMLHttpRequest();current=xhr;xhr.open('POST','/upload?code=$code');xhr.setRequestHeader('X-Filename',encodeURIComponent(file.name));xhr.setRequestHeader('X-Relative-Path',encodeURIComponent(file.webkitRelativePath||file.name));xhr.setRequestHeader('X-Mime',file.type||'application/octet-stream');xhr.upload.onprogress=e=>{const percent=e.lengthComputable?Math.round(e.loaded/e.total*100):0;status.textContent='업로드 중 '+(index+1)+' / '+total+'\n'+(file.webkitRelativePath||file.name)+'\n'+percent+'%'};xhr.onload=()=>{if(xhr.status!==200){reject(new Error('업로드 실패'));return}try{resolve(JSON.parse(xhr.responseText))}catch(e){resolve({ok:true})}};xhr.onerror=()=>reject(new Error('네트워크 오류'));xhr.onabort=()=>reject(new Error('사용자가 중지했습니다.'));xhr.send(file)})}
        send.onclick=async()=>{if(!selected.length){status.textContent='업로드할 파일이나 폴더를 선택해 주세요.';return}stopped=false;uploading=true;send.disabled=true;cancel.disabled=false;let done=0,duplicates=0;for(let i=0;i<selected.length;i++){if(stopped)break;try{const result=await uploadOne(selected[i],i,selected.length);result.duplicate?duplicates++:done++}catch(e){status.textContent=e.message;break}}current=null;uploading=false;send.disabled=!operationsEnabled;cancel.disabled=true;if(!stopped&&done+duplicates===selected.length)status.textContent='완료: 새 파일 '+done+'개 저장 · 중복 '+duplicates+'개 제외\n재생 목록에는 중복 없이 자동 반영됩니다.'};cancel.onclick=()=>{stopped=true;if(current)current.abort();status.textContent='업로드를 중지했습니다.'};
        async function act(action,button){if(button)button.classList.add('pressed');await fetch('/api/action?code=$code',{method:'POST',headers:{'X-Action':action}});setTimeout(()=>{if(button)button.classList.remove('pressed');refresh()},420)}
        const MODE_NOTICE={
          stop:'수동 정지로 전환할까요?\n\n지금 재생을 멈추고 수동 정지 상태가 됩니다.\n\n이 상태에서는 설정하신 시작 시각이 되어도 사진과 음악이 자동으로 재생되지 않습니다. 예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n다시 시간표대로 운영하시려면 [자동 운영으로 전환]을 눌러 주십시오.',
          start:'수동 재생으로 전환할까요?\n\n지금 바로 재생을 시작하고 수동 재생 상태가 됩니다.\n\n이 상태에서는 설정하신 종료 시각이 지나도 재생이 멈추지 않습니다. 예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n다시 시간표대로 운영하시려면 [자동 운영으로 전환]을 눌러 주십시오.',
          rules:'자동 운영으로 전환할까요?\n\n설정하신 예약 시간표에 따라 자동으로 운영합니다.\n\n현재 시각이 운영 시간 안이면 곧바로 재생을 시작하고, 운영 시간이 아니면 다음 시작 시각까지 기다립니다.'
        };
        async function confirmMode(action,button){if(!confirm(MODE_NOTICE[action]))return;await act(action,button)}
        async function toggleOperations(){if(operationsEnabled){if(!confirm('태블릿의 재생과 예약 기능을 모두 종료할까요?'))return;await act('shutdown')}else await act('restart');setTimeout(refresh,700)}
        async function refresh(){try{const s=await(await fetch('/api/status?code=$code')).json();operationsEnabled=s.operationsEnabled;const slide=s.running?(s.title||'재생 준비 중')+' · '+s.index+'/'+s.total+(s.paused?' · 일시정지':' · 재생 중'):'슬라이드쇼가 실행 중이 아닙니다.';document.getElementById('now').textContent=(operationsEnabled?slide:'모든 재생·예약 기능이 중지되었습니다.')+' · 음악 '+(s.musicPlaying?'재생 중':'정지');const labels={RULES:'⏰ 설정한 시간표로 작동 중',FORCE_RUNNING:s.running?'▶ 강제 재생 중 · 시간 제한 없음':'▶ 강제 시작 요청 중…',FORCE_STOPPED:'■ 강제 종료 상태'};document.getElementById('modeBadge').textContent=labels[s.playbackMode]||'시간표 상태 확인 중';document.querySelectorAll('.activeCommand').forEach(b=>b.classList.remove('activeCommand'));const active=s.playbackMode==='FORCE_RUNNING'&&s.running?'forceStart':s.playbackMode==='FORCE_STOPPED'?'forceStop':s.playbackMode==='RULES'?'rules':'';if(active)document.getElementById(active)?.classList.add('activeCommand');document.getElementById('power').textContent=operationsEnabled?'태블릿의 모든 기능 종료':'태블릿 기능 다시 시작';document.getElementById('powerHint').textContent=operationsEnabled?'종료 후에도 이 연결에서 다시 시작할 수 있습니다.':'원격 연결만 대기 중입니다. 위 버튼으로 다시 시작할 수 있습니다.';document.querySelectorAll('#controls button').forEach(b=>b.disabled=!operationsEnabled);if(!uploading)send.disabled=!operationsEnabled}catch(e){}}
        // 업로드 중에 이 페이지를 벗어나면 진행 중인 전송이 끊긴다.
        // 관리 버튼은 모두 새 창으로 열지만, 뒤로 가기나 창 닫기는 막을 수 없으므로 한 번 물어본다.
        window.addEventListener('beforeunload',e=>{if(uploading){e.preventDefault();e.returnValue=''}});
        refresh();setInterval(refresh,2000);
        </script></body></html>
    """.trimIndent()

    /**
     * 웹 전환 효과 목록. 앱의 목록을 그대로 내보내
     * 앱에 효과를 추가할 때 웹 쪽을 따로 고치지 않아도 되게 한다.
     */
    private fun transitionOptionsJson(): String =
        com.serotonin.imageslider.ui.photoTransitionOptions.joinToString(",", "[", "]") { option ->
            "{\"key\":\"${jsonEscape(option.key)}\",\"label\":\"${jsonEscape(option.label)}\"}"
        }

    private fun remoteSettingsPage(code: String): String {
        val transitionOptionsJson = transitionOptionsJson()
        return """
        <!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>세로토닌 원격 옵션 설정</title><style>
        *{box-sizing:border-box}body{font-family:system-ui,sans-serif;background:linear-gradient(145deg,#eeeafd,#edf7fc,#fff1f8);color:#322f48;max-width:980px;margin:auto;padding:18px}main{background:#ffffffdf;border:1px solid white;border-radius:28px;padding:24px;box-shadow:0 18px 60px #665f9922}header{display:flex;align-items:center;gap:16px;justify-content:space-between;flex-wrap:wrap}h1{margin:0}.back{text-decoration:none;padding:12px 16px;border-radius:14px;background:#ece8f8;color:#514a78;font-weight:800}.grid{display:grid;grid-template-columns:1fr 1fr;gap:16px;margin-top:20px}fieldset{border:1px solid #ddd7ed;border-radius:20px;padding:18px;background:#f8f6fcaa}legend{font-weight:850;padding:0 8px;color:#575078}.row{display:grid;grid-template-columns:minmax(150px,1fr) minmax(140px,1fr);align-items:center;gap:12px;margin:12px 0}.row label{font-weight:650}.row input:not([type=checkbox]),.row select,.row textarea{width:100%;padding:11px;border:1px solid #d2cbe5;border-radius:11px;background:white;font-size:1rem}.row input[type=checkbox]{width:24px;height:24px;justify-self:end}.row textarea{min-height:70px;resize:vertical}.breakEditor{display:grid;gap:7px;margin:10px 0}.breakDay{display:grid;grid-template-columns:72px 1fr 1fr;gap:7px;align-items:center}.breakDay label{display:flex;align-items:center;gap:5px;font-size:.88rem}.breakDay input[type=time]{min-width:0;width:100%;padding:7px;border:1px solid #d2cbe5;border-radius:9px;background:white}.save{position:sticky;bottom:12px;width:100%;margin-top:20px;padding:17px;border:0;border-radius:16px;background:#625b98;color:white;font-size:1.08rem;font-weight:850;box-shadow:0 10px 25px #4d477044}.save:active{transform:scale(.98)}#message{text-align:center;min-height:28px;margin-top:10px;font-weight:750;color:#4f856d}.hint{color:#716b7b;line-height:1.5}.tabs{display:flex;flex-wrap:wrap;gap:8px;margin:18px 0 6px}.tab{border:0;border-radius:13px;padding:12px 15px;background:#ece8f8;color:#514a78;font-weight:800;font-size:.98rem;cursor:pointer}.tab.on{background:#625b98;color:white}.panel{display:block}.panel[hidden]{display:none}.familyList{display:grid;gap:8px;margin:8px 0}.familyRow{display:grid;grid-template-columns:minmax(76px,1fr) minmax(136px,1fr) auto auto auto auto;gap:9px;align-items:center;background:white;border:1px solid #e2ddef;border-radius:12px;padding:11px}.familyRow input[type=text],.familyRow input[type=date]{width:100%;padding:10px;border:1px solid #d2cbe5;border-radius:10px;background:white;font-size:1rem}.fToggle{display:flex;align-items:center;gap:5px;font-size:.9rem;white-space:nowrap}.fToggle input{width:20px;height:20px}.fDel{padding:10px 13px;border:0;border-radius:10px;background:#fff2f5;color:#a33f5c;font-weight:800;cursor:pointer}.addFamily{width:100%;margin-top:4px;padding:14px;border:1px dashed #a29bc8;border-radius:14px;background:#f5f2fc;color:#514a78;font-weight:800;font-size:1rem;cursor:pointer}.diagnostics .row{grid-template-columns:minmax(120px,1fr) 1fr}@media(max-width:700px){body{padding:8px}main{padding:16px;border-radius:20px}.grid{grid-template-columns:1fr}.row{grid-template-columns:1fr 1fr}.familyRow{grid-template-columns:1fr}}
        </style></head><body><main><header><a class="back" href="/?code=$code">← 리모컨으로</a><h1>⚙️ 프로그램 옵션 설정</h1></header><p class="hint">태블릿의 설정 화면과 같은 순서로 구성했습니다. 저장하면 태블릿 앱과 예약에 즉시 반영됩니다. 폴더 선택과 Android 권한은 보안상 태블릿에서만 변경할 수 있습니다.</p>
        <nav class="tabs" id="tabs"></nav>

        <section class="panel" data-tab="0">
        <fieldset><legend>사진·영상 재생</legend>
          <div class="row"><label>사진 기능</label><input name="photoEnabled" type="checkbox"></div>
          <div class="row"><label>사진 표시 시간(초)</label><input name="photoIntervalSeconds" type="number" min="3" max="600"></div>
          <div class="row"><label>재생 순서</label><select name="photoOrder"><option value="SEQUENTIAL">순서대로</option><option value="SHUFFLE">무작위</option></select></div>
          <div class="row"><label>재시작 위치</label><select name="photoResumeMode"><option value="RESUME">이어서</option><option value="START_OVER">처음부터</option></select></div>
          <p class="hint">운영 시간과 요일별 휴식은 ‘시간 예약’ 탭에 있습니다.</p>
        </fieldset>
        <fieldset><legend>사진 표시 품질</legend>
          <div class="row"><label>화면 맞춤</label><select name="photoDisplayMode"><option value="FIT_BLUR">전체 보기·흐림 배경</option><option value="FIT_BLACK">전체 보기·검정 배경</option><option value="FILL_CROP">화면 채우기</option></select></div>
          <div class="row"><label>사진 순서 표시</label><input name="showPhotoProgress" type="checkbox"></div>
        </fieldset>
        <fieldset><legend>영상 소리</legend>
          <div class="row"><label>영상 소리 사용</label><input name="videoSoundEnabled" type="checkbox"></div>
          <div class="row"><label>영상 소리 음량(%)</label><input name="videoVolumePercent" type="number" min="0" max="100"></div>
          <p class="hint">영상 소리를 켜면 그동안 배경음악이 잠시 멈춥니다.</p>
        </fieldset>
        </section>

        <section class="panel" data-tab="1" hidden>
        <fieldset><legend>사진 전환 효과</legend>
          <div class="row"><label>전환 효과</label><select name="transitionType"></select></div>
          <div class="row"><label>전환 시간(ms)</label><input name="transitionDurationMs" type="number" min="200" max="5000" step="100"></div>
          <div class="row"><label>천천히 확대·이동</label><input name="kenBurnsEnabled" type="checkbox"></div>
          <p class="hint">조각·모자이크 계열 효과는 사진 위 덮개가 걷히며 그림이 드러납니다. 미리보기는 태블릿 화면에서 확인하실 수 있습니다.</p>
        </fieldset>
        </section>

        <section class="panel" data-tab="2" hidden>
        <fieldset><legend>음악 설정</legend>
          <div class="row"><label>음악 기능</label><input name="musicEnabled" type="checkbox"></div>
          <div class="row"><label>음악 순서</label><select name="musicOrder"><option value="SEQUENTIAL">순서대로</option><option value="SHUFFLE">무작위</option></select></div>
          <div class="row"><label>음악 재시작</label><select name="musicResumeMode"><option value="RESUME">이어서</option><option value="START_OVER">처음부터</option></select></div>
          <div class="row"><label>반복</label><select name="musicRepeatMode"><option value="ALL">전체 반복</option><option value="ONE">한 곡 반복</option><option value="NONE">반복 안 함</option></select></div>
          <div class="row"><label>앱 음악 음량(%)</label><input name="musicVolumePercent" type="number" min="0" max="100"></div>
          <div class="row"><label>페이드 인(ms)</label><input name="fadeInDurationMs" type="number" min="0" max="10000" step="100"></div>
          <div class="row"><label>페이드 아웃(ms)</label><input name="fadeOutDurationMs" type="number" min="0" max="10000" step="100"></div>
          <div class="row"><label>재생 음악 표시</label><input name="showNowPlaying" type="checkbox"></div>
          <p class="hint">곡 제목이 길면 슬라이드쇼의 미니 라디오에서 흘러가며 끝까지 보여 줍니다.</p>
        </fieldset>
        <fieldset><legend>시간대별 음악 크기</legend>
          <p class="hint">정해 둔 시간대에는 음악 크기가 저절로 바뀝니다. 어디에도 걸리지 않는 시간에는 위의 <strong>앱 음악 음량</strong>을 씁니다.<br>
          <strong>22:00~07:00</strong>처럼 밤을 가로지르는 시간도 됩니다. 시간대가 겹치면 <strong>위에 있는 것</strong>이 이깁니다.</p>
          <div id="volumeList" class="familyList"></div>
          <p id="volumeEmpty" class="hint" hidden>정해 둔 시간대가 없습니다. 아래 버튼으로 추가해 주세요.</p>
          <button type="button" id="volumeAdd" class="addFamily">＋ 시간대 추가</button>
        </fieldset>
        </section>

        <section class="panel" data-tab="3" hidden>
        <fieldset><legend>사진 위 정보</legend>
          <div class="row"><label>현재 날짜·시간</label><input name="showDateTime" type="checkbox"></div>
          <div class="row"><label>촬영 날짜</label><input name="showPhotoDate" type="checkbox"></div>
          <div class="row"><label>촬영 위치(사진 GPS)</label><input name="showLocation" type="checkbox"></div>
          <div class="row"><label>정보 글자 크기(%)</label><input name="overlayTextSizePercent" type="number" min="70" max="160" step="10"></div>
        </fieldset>
        <fieldset><legend>달력·날씨</legend>
          <div class="row"><label>작은 달력</label><input name="showCalendar" type="checkbox"></div>
          <div class="row"><label>달력 크기(%)</label><input name="calendarScalePercent" type="number" min="50" max="200" step="10"></div>
          <div class="row"><label>7일 날씨</label><input name="showWeather" type="checkbox"></div>
          <div class="row"><label>날씨 크기(%)</label><input name="weatherScalePercent" type="number" min="70" max="300" step="10"></div>
          <div class="row"><label>날씨 도시</label><input name="weatherCity" type="text" maxlength="60" placeholder="서울"></div>
          <div class="row"><label>태블릿 GPS 위치 사용</label><input name="weatherUseDeviceLocation" type="checkbox"></div>
        </fieldset>
        <fieldset><legend>몇 년 전 오늘</legend>
          <div class="row"><label>몇 년 전 오늘 표시</label><input name="showYearsAgoToday" type="checkbox"></div>
          <div class="row"><label>그 사진을 더 자주 보여주기</label><input name="yearsAgoTodayBoost" type="checkbox"></div>
          <p class="hint">오늘과 <strong>같은 월·일</strong>에 찍은 사진이면 촬영 날짜 옆에 ‘3년 전 오늘’처럼 표시합니다.<br>
          ‘더 자주 보여주기’를 켜면 사진 10장마다 그날 사진을 한 장씩 더 끼워 넣습니다. 촬영 날짜를 읽어야 해서 슬라이드쇼 시작 직후 잠시 뒤에 반영됩니다.</p>
        </fieldset>
        <fieldset><legend>가족 나이·생일</legend>
          <div class="row"><label>사진에 가족 나이 보이기</label><input name="showFamilyAges" type="checkbox"></div>
          <div class="row"><label>생일이면 축하 문구</label><input name="showBirthdayGreeting" type="checkbox"></div>
          <p><strong>등록된 가족</strong></p>
          <div id="familyList" class="familyList"></div>
          <p id="familyEmpty" class="hint" hidden>등록된 가족이 없습니다. 아래 버튼으로 추가해 주세요.</p>
          <button type="button" id="familyAdd" class="addFamily">＋ 가족 추가</button>
          <p class="hint">이름은 12자까지, 최대 12명입니다. 이름과 생년월일을 모두 채운 줄만 저장됩니다.</p>
          <p class="hint"><strong>음력</strong> — 생년월일의 월·일을 음력으로 읽어 해마다 양력 날짜를 다시 계산합니다.<br>
          <strong>생일 알림</strong> — 평소대로 촬영일 나이를 보여 주면서, 생일 30일 전부터 당일까지 예고를 더 띄웁니다.<br>
          <strong>생일 전에만</strong> — 평소에는 사진 위에 나오지 않다가 생일 30일 전부터만 나옵니다. 이때는 촬영일 나이가 아니라 <strong>생일 날짜와 그 해 나이</strong>를 보여 주어 선물이나 잔치를 미리 준비하실 수 있습니다.</p>
        </fieldset>
        </section>

        <section class="panel" data-tab="4" hidden>
        <fieldset><legend>사진·영상 운영 시간</legend>
          <div class="row"><label>시작 시각</label><input name="photoStartTime" type="time"></div>
          <div class="row"><label>종료 시각</label><input name="photoEndTime" type="time"></div>
          <p><strong>요일별 휴식 시간</strong></p><div class="breakEditor" data-break="photoBreakSchedule"></div>
        </fieldset>
        <fieldset><legend>음악 운영 시간</legend>
          <button type="button" id="copySchedule" class="addFamily">사진·영상 운영 시간과 똑같이 맞추기</button>
          <p class="hint">누르면 위 사진·영상의 시작·종료 시각과 요일별 휴식을 그대로 가져옵니다. 지금 음악에 입력된 값은 덮어씁니다. 실제 저장은 아래 [태블릿에 옵션 저장]을 눌러야 됩니다.</p>
          <div class="row"><label>음악 시작</label><input name="musicStartTime" type="time"></div>
          <div class="row"><label>음악 종료</label><input name="musicEndTime" type="time"></div>
          <p><strong>요일별 휴식 시간</strong></p><div class="breakEditor" data-break="musicBreakSchedule"></div>
        </fieldset>
        <fieldset><legend>태블릿을 재우지 않기</legend>
          <div class="row"><label>깊은 절전에 들어가지 않기</label><input name="preventDeepSleep" type="checkbox"></div>
          <p class="hint">운영 시간이 끝나도 태블릿이 깊이 잠들지 않게 합니다. <strong>화면은 꺼지고 소리도 나지 않으며</strong> 원격 연결만 대기합니다.<br>
          이 태블릿은 밤사이 스스로 꺼지는 일이 있었습니다. 잠들고 깨어나는 순간에 생기는 문제를 피하려는 설정입니다. 화면이 꺼진 상태라 전력 소모는 거의 늘지 않습니다.</p>
        </fieldset>
        <fieldset><legend>휴식·종료 시 화면 끄기</legend>
          <div class="row"><label>화면도 함께 끄기</label><input name="screenOffOnBreak" type="checkbox"></div>
          <p class="hint">휴식이 시작되거나 운영 시간이 끝날 때 태블릿 화면까지 끕니다. 가족이 모두 없는 시간에 화면만 켜져 있는 것을 막습니다.<br>
          곧바로 끄려면 태블릿에서 <strong>설정 → 시간 예약 → ‘화면 즉시 끄기 권한’</strong>을 한 번 허용해야 합니다. 보안상 태블릿에서만 허용할 수 있습니다. 허용하지 않으면 태블릿의 화면 꺼짐 시간이 지난 뒤 꺼집니다.</p>
        </fieldset>
        <fieldset><legend>배터리가 부족할 때</legend>
          <div class="row"><label>배터리 절약 대기</label><input name="batterySaverEnabled" type="checkbox"></div>
          <div class="row"><label>이 잔량에서 멈춤(%)</label><input name="batteryStopPercent" type="number" min="5" max="90" step="5"></div>
          <div class="row"><label>이 잔량에서 다시 시작(%)</label><input name="batteryResumePercent" type="number" min="10" max="100" step="5"></div>
          <p class="hint">충전기가 빠졌거나 정전이 나서 배터리가 바닥나기 전에, 재생을 멈추고 화면을 끈 채 충전을 기다립니다. 태블릿 알림과 홈 화면으로 충전을 부탁합니다.<br>
          충전되어 잔량이 회복되면 <strong>그때가 운영 시간인지 다시 확인한 뒤</strong> 알아서 다시 시작합니다.<br>
          다시 시작하는 값은 멈추는 값보다 <strong>넉넉히 높게</strong> 두세요. 두 값이 붙어 있으면 그 언저리에서 켜졌다 꺼졌다를 반복합니다. 낮게 넣으면 태블릿이 자동으로 올려 잡습니다.</p>
        </fieldset>
        <fieldset><legend>재부팅 후 자동 시작</legend>
          <div class="row"><label>부팅 후 자동 시작</label><input name="autoStartOnBoot" type="checkbox"></div>
          <p class="hint">태블릿이 재부팅되면 운영 시간과 요일별 휴식을 확인한 뒤 10초 후 자동으로 복구합니다.</p>
        </fieldset>
        </section>

        <section class="panel" data-tab="5" hidden>
        <fieldset><legend>화면·사람 감지</legend>
          <div class="row"><label>가로 화면으로 고정</label><input name="landscapeOrientation" type="checkbox"></div>
          <p class="hint"><strong>켜면</strong> 태블릿을 돌려도 항상 가로로 보입니다. 벽에 고정해 두고 쓸 때 좋습니다.<br>
          <strong>끄면</strong> 태블릿을 돌리는 대로 화면도 따라 돕니다. 이때는 태블릿 자체의 «화면 자동 회전»도 함께 켜져 있어야 합니다.</p>
          <div class="row"><label>몰입형 전체화면</label><input name="immersiveMode" type="checkbox"></div>
          <div class="row"><label>사람 감지 화면 보호</label><input name="personDetectionEnabled" type="checkbox"></div>
          <div class="row"><label>사람 없음 대기(분)</label><input name="personAbsenceMinutes" type="number" min="1" max="120"></div>
          <div class="row"><label>화면 보호 사용</label><input name="screenProtectionEnabled" type="checkbox"></div>
          <div class="row"><label>어둡게 전환(분)</label><input name="dimAfterMinutes" type="number" min="1" max="120"></div>
          <div class="row"><label>검은 화면(분)</label><input name="blackAfterMinutes" type="number" min="1" max="240"></div>
          <p class="hint">카메라·알람·배터리 권한은 보안상 태블릿에서만 허용할 수 있습니다.</p>
        </fieldset>
        </section>

        <section class="panel" data-tab="6" hidden>
        <fieldset><legend>상태</legend>
          <div id="diagnostics" class="diagnostics">불러오는 중…</div>
        </fieldset>
        <fieldset><legend>휴지통</legend>
          <div class="row"><label>보관 기간(일)</label><input name="trashRetentionDays" type="number" min="1" max="365"></div>
          <p class="hint">슬라이드쇼에서 지운 사진·영상·음악이 여기에 담깁니다. 보관 기간이 지나면 저절로 완전히 지워집니다.<br>
          되돌린 파일은 원래 폴더가 아니라 <strong>DCIM(음악은 Music)의 Serotonin Image Slider 폴더</strong>로 돌아옵니다. 원래 폴더는 그 사이 권한이 풀려 있을 수 있어 확실하지 않기 때문입니다.</p>
          <div id="trashList" class="familyList">불러오는 중…</div>
          <button type="button" id="trashReload" class="addFamily">휴지통 새로고침</button>
        </fieldset>
        <fieldset><legend>오류 보고</legend>
          <div class="row"><label>오류 보고 이메일</label><input name="errorReportEmail" type="email" maxlength="160"></div>
          <p class="hint">오류 로그 전송과 설정 백업 파일 저장은 태블릿 설정 화면에서 하실 수 있습니다.</p>
        </fieldset>
        </section>

        <button id="save" class="save">태블릿에 옵션 저장</button><div id="message"></div>
        <script>
        let root=null;const message=document.getElementById('message');
        // 태블릿 설정 화면과 같은 순서·이름의 탭
        const TAB_NAMES=['사진·영상','전환 효과','음악','화면 표시','시간 예약','시스템','진단·백업'];
        const tabBar=document.getElementById('tabs');
        tabBar.innerHTML=TAB_NAMES.map((n,i)=>'<button type="button" class="tab'+(i===0?' on':'')+'" data-go="'+i+'">'+n+'</button>').join('');
        tabBar.onclick=e=>{const go=e.target.dataset.go;if(go===undefined)return;
          tabBar.querySelectorAll('.tab').forEach(b=>b.classList.toggle('on',b.dataset.go===go));
          document.querySelectorAll('.panel').forEach(p=>p.hidden=p.dataset.tab!==go);
          window.scrollTo({top:0,behavior:'smooth'});};
        // 전환 효과 목록은 앱과 어긋나지 않도록 서버가 준 값으로 채운다.
        const TRANSITIONS=$transitionOptionsJson;
        document.querySelector('[name=transitionType]').innerHTML=TRANSITIONS.map(t=>'<option value="'+t.key+'">'+t.label+'</option>').join('');
        // 가족 목록은 `이름|yyyy-MM-dd|알림|L` 을 ';' 로 이어 붙인 문자열이다.
        // 앱의 FamilyAges.encode 와 같은 형식으로 만들어야 태블릿에서 그대로 읽힌다.
        // 네 번째 칸은 표식 모음이다. L=음력, B=생일 전에만 보이기, 둘 다면 LB.
        const MAX_FAMILY=12,FAMILY_NAME_MAX=12;
        function familyRows(){return document.querySelectorAll('#familyList .familyRow')}
        function updateFamilyEmpty(){document.getElementById('familyEmpty').hidden=familyRows().length>0}
        function addFamilyRow(name,date,notice,lunar,onlyBefore){
          const box=document.getElementById('familyList');
          if(familyRows().length>=MAX_FAMILY){alert('가족은 최대 '+MAX_FAMILY+'명까지 등록할 수 있습니다.');return}
          const row=document.createElement('div');row.className='familyRow';
          row.innerHTML='<input class="fName" type="text" maxlength="'+FAMILY_NAME_MAX+'" placeholder="이름">'+
            '<input class="fDate" type="date">'+
            '<label class="fToggle"><input class="fLunar" type="checkbox">음력</label>'+
            '<label class="fToggle"><input class="fAlert" type="checkbox">생일 알림</label>'+
            '<label class="fToggle"><input class="fOnly" type="checkbox">생일 전에만</label>'+
            '<button type="button" class="fDel">삭제</button>';
          // 이름에 <, & 가 들어가도 깨지지 않도록 값은 HTML 이 아니라 속성으로 넣는다.
          row.querySelector('.fName').value=name||'';
          row.querySelector('.fDate').value=date||'';
          row.querySelector('.fLunar').checked=!!lunar;
          row.querySelector('.fAlert').checked=!!notice;
          row.querySelector('.fOnly').checked=!!onlyBefore;
          row.querySelector('.fDel').onclick=()=>{row.remove();updateFamilyEmpty()};
          box.appendChild(row);updateFamilyEmpty();
        }
        function renderFamily(text){
          document.getElementById('familyList').innerHTML='';
          (text||'').split(';').map(x=>x.trim()).filter(Boolean).slice(0,MAX_FAMILY).forEach(r=>{
            const f=r.split('|'),flags=(f[3]||'').toUpperCase();
            addFamilyRow(f[0]||'',f[1]||'',f[2]==='1',flags.indexOf('L')>=0,flags.indexOf('B')>=0)});
          updateFamilyEmpty();
        }
        document.getElementById('familyAdd').onclick=()=>addFamilyRow('','',false,false,false);
        // 이름과 생년월일이 모두 있는 줄만 저장한다. 비어 있는 줄 수를 함께 돌려준다.
        function saveFamily(){const out=[];let skipped=0;
          familyRows().forEach(row=>{
            const name=row.querySelector('.fName').value.replace(/[;|]/g,'').trim().slice(0,FAMILY_NAME_MAX);
            const date=row.querySelector('.fDate').value;
            if(!name||!/^\d{4}-\d{2}-\d{2}$/.test(date)){skipped++;return}
            const on=row.querySelector('.fAlert').checked?'1':'0';
            const flags=(row.querySelector('.fLunar').checked?'L':'')+(row.querySelector('.fOnly').checked?'B':'');
            out.push(flags?name+'|'+date+'|'+on+'|'+flags:on==='1'?name+'|'+date+'|1':name+'|'+date)});
          return {text:out.slice(0,MAX_FAMILY).join(';'),skipped:skipped};
        }
        // 시간대별 음악 크기. `HH:mm-HH:mm=NN` 을 ';' 로 이은 문자열이며 앱의 VolumeSchedule 과 같은 형식이다.
        // 가족 줄과 마찬가지로 name 속성을 붙이지 않는다. 붙이면 아래 [name] 저장 고리가 엉뚱한 키로 담는다.
        const MAX_VOLUME_RANGES=8;
        function volumeRows(){return document.querySelectorAll('#volumeList .familyRow')}
        function updateVolumeEmpty(){document.getElementById('volumeEmpty').hidden=volumeRows().length>0}
        function addVolumeRow(start,end,percent){
          const box=document.getElementById('volumeList');
          if(volumeRows().length>=MAX_VOLUME_RANGES){alert('시간대는 최대 '+MAX_VOLUME_RANGES+'개까지 정할 수 있습니다.');return}
          const row=document.createElement('div');row.className='familyRow';
          row.innerHTML='<input class="vStart" type="time"><input class="vEnd" type="time">'+
            '<label class="fToggle"><input class="vPercent" type="number" min="0" max="100" step="5" style="width:76px">%</label>'+
            '<button type="button" class="fDel">삭제</button>';
          row.querySelector('.vStart').value=start||'22:00';
          row.querySelector('.vEnd').value=end||'07:00';
          row.querySelector('.vPercent').value=percent===undefined?25:percent;
          row.querySelector('.fDel').onclick=()=>{row.remove();updateVolumeEmpty()};
          box.appendChild(row);updateVolumeEmpty();
        }
        function renderVolume(text){
          document.getElementById('volumeList').innerHTML='';
          (text||'').split(';').map(x=>x.trim()).filter(Boolean).slice(0,MAX_VOLUME_RANGES).forEach(r=>{
            const p=r.split('='),range=(p[0]||'').split('-');
            if(range.length===2)addVolumeRow(range[0],range[1],Number(p[1]))});
          updateVolumeEmpty();
        }
        document.getElementById('volumeAdd').onclick=()=>addVolumeRow('22:00','07:00',25);
        function saveVolume(){return [...volumeRows()].map(r=>{
          const s=r.querySelector('.vStart').value,e=r.querySelector('.vEnd').value;
          const p=Math.max(0,Math.min(100,Number(r.querySelector('.vPercent').value)||0));
          return (s&&e)?s+'-'+e+'='+p:''}).filter(Boolean).join(';')}
        // 휴지통. 되돌리기와 완전 삭제는 저장 버튼과 무관하게 곧바로 반영된다.
        async function loadTrash(){const box=document.getElementById('trashList');
          try{const d=await(await fetch('/api/trash?code=$code')).json();
            if(!d.items.length){box.innerHTML='<p class="hint">휴지통이 비어 있습니다.</p>';return}
            box.innerHTML=d.items.map(x=>'<div class="familyRow"><div><strong>'+esc(x.name)+'</strong><br><span class="hint">'+esc(x.kind)+' · '+esc(x.deletedAt)+' 삭제</span></div>'+
              '<button type="button" class="addFamily" data-restore="'+esc(x.id)+'" style="margin:0">되돌리기</button>'+
              '<button type="button" class="fDel" data-purge="'+esc(x.id)+'">완전 삭제</button></div>').join('');
            box.querySelectorAll('[data-restore]').forEach(b=>b.onclick=()=>trashAction('restore',b.dataset.restore));
            box.querySelectorAll('[data-purge]').forEach(b=>b.onclick=()=>{if(confirm('이 파일을 완전히 지울까요? 되돌릴 수 없습니다.'))trashAction('delete',b.dataset.purge)});
          }catch(e){box.textContent='휴지통을 불러오지 못했습니다.'}}
        async function trashAction(action,id){try{
            const r=await fetch('/api/trash?code=$code',{method:'POST',headers:{'X-Trash-Action':action,'X-Trash-Id':id}});
            const d=await r.json();if(!r.ok)throw new Error(d.error||'실패했습니다.');
            message.textContent=action==='restore'?'✓ 되돌렸습니다. Serotonin Image Slider 폴더에 있습니다.':'완전히 지웠습니다.';
            loadTrash()}catch(e){alert(e.message)}}
        function esc(t){return String(t==null?'':t).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
        document.getElementById('trashReload').onclick=loadTrash;
        async function loadDiagnostics(){try{const s=await(await fetch('/api/status?code=$code')).json();
          document.getElementById('diagnostics').innerHTML=
            '<div class="row"><label>운영 방식</label><span>'+({RULES:'자동 운영',FORCE_RUNNING:'수동 재생',FORCE_STOPPED:'수동 정지'}[s.playbackMode]||s.playbackMode)+'</span></div>'+
            '<div class="row"><label>슬라이드쇼</label><span>'+(s.running?('재생 중 · '+s.index+' / '+s.total):'정지')+'</span></div>'+
            '<div class="row"><label>음악</label><span>'+(s.musicPlaying?('재생 중 · '+(s.musicTitle||'')):'정지')+'</span></div>'+
            '<div class="row"><label>모든 기능</label><span>'+(s.operationsEnabled?'켜짐':'종료됨')+'</span></div>'}
          catch(e){document.getElementById('diagnostics').textContent='상태를 불러오지 못했습니다.'}}
        const dayNames=['월','화','수','목','금','토','일'];document.querySelectorAll('.breakEditor').forEach(box=>{box.innerHTML=dayNames.map((d,i)=>'<div class="breakDay" data-day="'+(i+1)+'"><label><input type="checkbox">'+d+'요일</label><input class="start" type="time" value="08:00"><input class="end" type="time" value="16:00"></div>').join('')});
        function loadBreak(box,text){const values={};(text||'').split(';').forEach(x=>{const p=x.split('=');if(p.length===2)values[p[0]]=p[1].split('-')});box.querySelectorAll('.breakDay').forEach(row=>{const v=values[row.dataset.day],check=row.querySelector('[type=checkbox]');check.checked=!!v;if(v){row.querySelector('.start').value=v[0];row.querySelector('.end').value=v[1]}row.querySelectorAll('[type=time]').forEach(x=>x.disabled=!check.checked);check.onchange=()=>row.querySelectorAll('[type=time]').forEach(x=>x.disabled=!check.checked)})}
        function saveBreak(box){return [...box.querySelectorAll('.breakDay')].filter(r=>r.querySelector('[type=checkbox]').checked).map(r=>r.dataset.day+'='+r.querySelector('.start').value+'-'+r.querySelector('.end').value).join(';')}
        // 음악 시간표를 사진·영상과 똑같이 맞춘다. 화면 값만 바꾸고 실제 저장은 [태블릿에 옵션 저장]이 한다.
        document.getElementById('copySchedule').onclick=()=>{
          document.querySelector('[name=musicStartTime]').value=document.querySelector('[name=photoStartTime]').value;
          document.querySelector('[name=musicEndTime]').value=document.querySelector('[name=photoEndTime]').value;
          loadBreak(document.querySelector('[data-break="musicBreakSchedule"]'),saveBreak(document.querySelector('[data-break="photoBreakSchedule"]')));
          message.textContent='음악 시간표를 사진·영상과 같게 맞췄습니다. 아래 [태블릿에 옵션 저장]을 눌러 주세요.';
        };
        async function load(){try{root=await(await fetch('/api/settings?code=$code')).json();const s=root.settings;document.querySelectorAll('[name]').forEach(e=>{const v=s[e.name];if(e.type==='checkbox')e.checked=!!v;else if(v!==undefined)e.value=v});document.querySelectorAll('.breakEditor').forEach(box=>loadBreak(box,s[box.dataset.break]));renderFamily(s.familyMembers);renderVolume(s.musicVolumeSchedule);loadDiagnostics();loadTrash();message.textContent='태블릿의 현재 설정을 불러왔습니다.'}catch(e){message.textContent='설정을 불러오지 못했습니다.'}}
        document.getElementById('save').onclick=async()=>{if(!root)return;const s=root.settings;
          // 가족 줄은 name 속성이 없으므로 아래 일괄 처리에 걸리지 않는다. 따로 넣는다.
          const family=saveFamily();
          if(family.skipped&&!confirm('이름 또는 생년월일이 비어 있는 '+family.skipped+'줄이 있습니다.\n이 줄은 저장되지 않습니다. 계속할까요?'))return;
          document.querySelectorAll('[name]').forEach(e=>{if(e.type==='checkbox')s[e.name]=e.checked;else if(e.type==='number')s[e.name]=Number(e.value);else s[e.name]=e.value});document.querySelectorAll('.breakEditor').forEach(box=>s[box.dataset.break]=saveBreak(box));s.familyMembers=family.text;s.musicVolumeSchedule=saveVolume();message.textContent='저장 중…';try{const r=await fetch('/api/settings?code=$code',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(root)});const d=await r.json();if(!r.ok)throw new Error(d.error||'저장 실패');message.textContent='✓ 태블릿에 저장하고 예약을 갱신했습니다.'}catch(e){message.textContent='저장 실패: '+e.message}};load();
        </script></main></body></html>
    """.trimIndent()
    }

    private fun libraryPage(code: String, music: Boolean): String {
        val type = if (music) "music" else "visual"
        val title = if (music) "보유 음악 관리" else "보유 사진·영상 관리"
        val kindName = if (music) "음악" else "사진·영상"
        val empty = if (music) "표시할 음악이 없습니다." else "표시할 사진이나 영상이 없습니다."
        return """
        <!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>$title</title><style>
        *{box-sizing:border-box}body{font-family:system-ui,sans-serif;background:linear-gradient(145deg,#eeeafd,#edf7fc,#fff1f8);color:#322f48;max-width:1100px;margin:0 auto;padding:18px}main{background:#ffffffdf;border:1px solid #fff;border-radius:28px;padding:24px;min-height:80vh}header{display:flex;gap:12px;align-items:center;justify-content:space-between;flex-wrap:wrap}.headerActions{display:flex;gap:8px;flex-wrap:wrap}h1{margin:0}.back,.action{text-decoration:none;border:0;border-radius:13px;padding:12px 15px;background:#716aa6;color:white;font-weight:750;cursor:pointer}.toolbar{display:grid;grid-template-columns:1fr 1fr auto;gap:9px;margin:18px 0}.toolbar input,.toolbar select{width:100%;padding:13px;border:1px solid #d6d0e7;border-radius:13px;background:white;font-size:1rem}.danger{background:#b75f78}.allDanger{background:#8f2949}.danger:disabled{opacity:.45}.info{color:#6f6a7b;margin:10px 0}.gallery{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:13px}.media{position:relative;overflow:hidden;border-radius:17px;background:#eeebf5;box-shadow:0 5px 15px #554f7620}.media img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover}.select{position:absolute;top:9px;left:9px;width:25px;height:25px;z-index:2}.play{position:absolute;top:9px;right:9px;background:#29243dcc;color:white;padding:5px 8px;border-radius:20px}.details{padding:10px}.name{font-weight:750;overflow-wrap:anywhere}.meta{font-size:.78rem;color:#726d7c;margin-top:4px}.actions{display:grid;grid-template-columns:1fr 1fr;gap:6px;padding:0 9px 10px}.actions a,.actions button{text-align:center;text-decoration:none;border:0;font-size:.8rem;padding:9px;border-radius:9px;background:white;color:#544d7d}.actions .delete{color:#a33f5c;background:#fff2f5}.musicList{display:grid;gap:10px}.musicRow{position:relative;background:#eeebf5;border-radius:16px;padding:14px 14px 14px 52px}.musicRow .select{top:18px;left:15px}.musicRow audio{width:100%;height:38px;margin-top:9px}.musicActions{display:flex;gap:7px;margin-top:9px}.musicActions a,.musicActions button{flex:1;text-align:center;text-decoration:none;border:0;border-radius:9px;padding:9px;background:white;color:#544d7d}.musicActions .delete{color:#a33f5c;background:#fff2f5}.empty{text-align:center;padding:50px;color:#716c7c}@media(max-width:600px){body{padding:8px}main{padding:15px;border-radius:20px}.toolbar{grid-template-columns:1fr}.gallery{grid-template-columns:repeat(2,minmax(0,1fr))}.headerActions{width:100%}.action{flex:1}}
        </style></head><body><main><header><div><a class="back" href="/?code=$code">← 메인으로</a></div><h1>$title</h1><div class="headerActions"><button id="deleteSelected" class="action danger" disabled>선택 삭제</button><button id="deleteAll" class="action allDanger">전체 삭제</button></div></header><p class="info">폴더를 선택해 안의 파일만 볼 수 있습니다. 삭제한 원본 파일은 복구할 수 없습니다.</p><div class="toolbar"><select id="folder"><option value="">전체 폴더</option></select><input id="search" type="search" placeholder="파일 이름 검색"><button id="reload" class="action">새로고침</button></div><div id="info" class="info">태블릿에서 목록을 읽는 중…</div><div id="items"></div></main>
        <script>
        const mediaType='$type',kindName='$kindName',box=document.getElementById('items'),info=document.getElementById('info'),search=document.getElementById('search'),folder=document.getElementById('folder'),deleteSelected=document.getElementById('deleteSelected'),deleteAll=document.getElementById('deleteAll');let all=[],selected=new Set();
        function esc(v){const d=document.createElement('div');d.textContent=v;return d.innerHTML}function size(v){if(!v)return '';if(v<1048576)return Math.max(1,Math.round(v/1024))+' KB';return (v/1048576).toFixed(1)+' MB'}
        function updateSelection(){deleteSelected.disabled=!selected.size;deleteSelected.textContent=selected.size?'선택 '+selected.size+'개 삭제':'선택 삭제'}
        function card(x){const media='<a href="/media?code=$code&id='+encodeURIComponent(x.id)+'" target="_blank"><img loading="lazy" src="/thumbnail?code=$code&id='+encodeURIComponent(x.id)+'" alt="'+esc(x.name)+'">'+(x.video?'<span class="play">▶ 영상</span>':'')+'</a>';return '<article class="media"><input class="select" type="checkbox" data-id="'+x.id+'" '+(selected.has(x.id)?'checked':'')+'>'+media+'<div class="details"><div class="name">'+esc(x.name)+'</div><div class="meta">'+esc(x.folder)+' · '+(x.video?'영상':'사진')+(size(x.size)?' · '+size(x.size):'')+'</div></div><div class="actions"><a href="/media?code=$code&id='+encodeURIComponent(x.id)+'&download=1">저장</a><button class="delete" data-delete="'+x.id+'" data-name="'+encodeURIComponent(x.name)+'">삭제</button></div></article>'}
        function musicRow(x){return '<article class="musicRow"><input class="select" type="checkbox" data-id="'+x.id+'" '+(selected.has(x.id)?'checked':'')+'><div class="name">'+esc(x.name)+'</div><div class="meta">'+esc(x.folder)+(size(x.size)?' · '+size(x.size):'')+'</div><audio controls preload="none" src="/media?code=$code&id='+encodeURIComponent(x.id)+'"></audio><div class="musicActions"><a href="/media?code=$code&id='+encodeURIComponent(x.id)+'&download=1">저장</a><button class="delete" data-delete="'+x.id+'" data-name="'+encodeURIComponent(x.name)+'">삭제</button></div></article>'}
        function render(){const q=search.value.trim().toLowerCase(),f=folder.value;const shown=all.filter(x=>(!q||x.name.toLowerCase().includes(q))&&(!f||x.folder===f));info.textContent='전체 '+all.length+'개 · 표시 '+shown.length+'개';box.className=mediaType==='music'?'musicList':'gallery';box.innerHTML=shown.length?shown.map(x=>mediaType==='music'?musicRow(x):card(x)).join(''):'<div class="empty">$empty</div>';box.querySelectorAll('[data-id]').forEach(el=>el.onchange=()=>{el.checked?selected.add(el.dataset.id):selected.delete(el.dataset.id);updateSelection()});box.querySelectorAll('[data-delete]').forEach(el=>el.onclick=()=>removeOne(el.dataset.delete,decodeURIComponent(el.dataset.name)))}
        async function load(){info.textContent='태블릿에서 목록을 읽는 중…';box.innerHTML='';try{const r=await fetch('/api/library?type='+mediaType+'&code=$code');if(!r.ok)throw new Error();const d=await r.json();all=d.items||[];selected.clear();const folders=[...new Set(all.map(x=>x.folder))].sort();folder.innerHTML='<option value="">전체 폴더</option>';folders.forEach(f=>{const o=document.createElement('option');o.value=f;o.textContent=f;folder.appendChild(o)});updateSelection();render()}catch(e){info.textContent='목록을 불러오지 못했습니다. 다시 시도해 주세요.'}}
        async function requestDelete(id){const r=await fetch('/api/delete?code=$code',{method:'POST',headers:{'X-Media-Id':id}});const d=await r.json().catch(()=>({}));if(!r.ok)throw new Error(d.error||'삭제하지 못했습니다.');all=all.filter(x=>x.id!==id);selected.delete(id)}
        async function removeOne(id,name){if(!confirm('태블릿에서 다음 원본 파일을 삭제할까요?\n\n'+name+'\n\n삭제 후에는 복구할 수 없습니다.'))return;try{await requestDelete(id);render();updateSelection()}catch(e){alert(e.message)}}
        deleteSelected.onclick=async()=>{const ids=[...selected];if(!ids.length||!confirm('선택한 '+ids.length+'개의 원본 파일을 삭제할까요?\n삭제 후에는 복구할 수 없습니다.'))return;deleteSelected.disabled=true;let failed=0;for(const id of ids){try{await requestDelete(id)}catch(e){failed++}}render();updateSelection();alert(failed?'삭제 완료, 실패 '+failed+'개':'선택한 파일을 삭제했습니다.')};
        deleteAll.onclick=async()=>{if(!all.length){alert('삭제할 '+kindName+' 파일이 없습니다.');return}if(!confirm('태블릿에 있는 '+kindName+' 파일 '+all.length+'개를 전부 삭제하시겠습니까?\n\n폴더 필터와 관계없이 전체 원본 파일이 삭제됩니다.'))return;if(!confirm('최종 경고\n\n정말로 '+kindName+' 전체를 삭제하시겠습니까?\n삭제 후에는 복구할 수 없습니다.'))return;deleteAll.disabled=true;deleteAll.textContent='전체 삭제 중…';try{const r=await fetch('/api/delete-all?code=$code',{method:'POST',headers:{'X-Media-Type':mediaType,'X-Confirm':'DELETE_ALL_CONFIRMED'}});const d=await r.json().catch(()=>({}));if(!r.ok)throw new Error(d.error||'전체 삭제하지 못했습니다.');await load();alert('전체 삭제 완료: '+d.deleted+'개'+(d.failed?' · 실패 '+d.failed+'개':''))}catch(e){alert(e.message)}finally{deleteAll.disabled=false;deleteAll.textContent='전체 삭제'}};
        search.oninput=render;folder.onchange=render;document.getElementById('reload').onclick=load;load();
        </script></body></html>
        """.trimIndent()
    }

    private fun legacyUploadPage(code: String) = """
        <!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>세로토닌 미디어 업로드</title><style>
        *{box-sizing:border-box}body{font-family:system-ui,sans-serif;background:linear-gradient(145deg,#eeeafd,#edf7fc,#fff1f8);color:#322f48;max-width:980px;margin:0 auto;padding:22px}main{background:#ffffffdd;border:1px solid #fff;border-radius:30px;padding:30px;box-shadow:0 18px 60px #665f9922}h1{font-size:1.8rem;margin-top:0}.quick{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:22px}.quick a{text-align:center;text-decoration:none;background:#edeafb;color:#504a78;padding:14px;border-radius:15px;font-weight:750}.panel{scroll-margin-top:14px;background:#f7f5fcaa;padding:20px;border-radius:22px;margin:18px 0}.panel h2{margin:0 0 8px}.gallerybar{display:flex;gap:10px;align-items:center;margin:14px 0}.gallerybar input{flex:1;min-width:0;padding:13px;border:1px solid #d6d0e7;border-radius:13px;font-size:1rem}.gallerybar button{width:auto;padding:13px 17px}.gallery{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:12px}.media{position:relative;overflow:hidden;border-radius:17px;background:#e9e6f2;box-shadow:0 5px 15px #554f7620}.media img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover}.media .info{padding:9px 10px}.media .name{font-size:.88rem;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.media .meta{font-size:.75rem;color:#726d7c;margin-top:3px}.media .play{position:absolute;top:9px;right:9px;background:#29243dcc;color:white;padding:5px 8px;border-radius:20px}.media .actions{display:grid;grid-template-columns:1fr 1fr;gap:6px;padding:0 9px 10px}.media .actions a{text-align:center;text-decoration:none;font-size:.78rem;padding:7px;border-radius:9px;background:#fff;color:#544d7d}.empty{text-align:center;padding:34px;color:#716c7c}.pickers{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:22px 0}.picker{display:flex;min-height:128px;align-items:center;justify-content:center;text-align:center;padding:20px;border:2px dashed #a29bc8;border-radius:20px;background:#f5f2fc;font-size:1.05rem;cursor:pointer}.picker input{display:none}button{width:100%;padding:18px;border:0;border-radius:16px;background:#716aa6;color:white;font-size:1.05rem;font-weight:750;box-shadow:0 8px 18px #716aa633;transition:transform .12s,box-shadow .12s,filter .12s}button:active,button.pressed{transform:scale(.94);filter:brightness(.88)}button:disabled{opacity:.5}.danger{margin-top:10px;background:#f7e6ef;color:#8b4569;box-shadow:none}.danger:disabled{display:none}#status{white-space:pre-wrap;margin-top:18px;line-height:1.6;padding:15px;border-radius:15px;background:#f3f1f8}.hint{color:#6f6a7b;font-size:.94rem}#now{padding:15px;border-radius:16px;background:white;font-weight:800}#modeBadge{display:inline-block;margin-top:8px;padding:7px 12px;border-radius:99px;background:#e8e4f6}.activeCommand{outline:4px solid #8fd0b4;background:#4f8f75!important}@media(max-width:520px){body{padding:10px}main{padding:18px;border-radius:22px}.pickers{grid-template-columns:1fr}.picker{min-height:104px}.gallery{grid-template-columns:repeat(2,minmax(0,1fr))}.gallerybar{align-items:stretch}.gallerybar button{padding:10px}}</style></head>
        <body><main><h1>세로토닌 미디어</h1><p class="hint">✅ 이 브라우저는 신뢰 기기로 등록됩니다. PC에서는 현재 주소를 즐겨찾기에 저장하세요. 네트워크 검색 이름은 <strong>Serotonin Gallery</strong>입니다.</p><nav class="quick"><a href="#galleryPanel">🖼️ 보유 사진 보기</a><a href="#uploadPanel">⬆️ 새 파일 올리기</a></nav>
        <section id="galleryPanel" class="panel"><h2>태블릿 보유 사진·영상</h2><p class="hint">슬라이드쇼에서 사용하는 사진과 영상을 확인합니다. 사진을 누르면 원본이 열립니다.</p><div class="gallerybar"><input id="gallerySearch" type="search" placeholder="파일 이름 검색"><button id="galleryReload">새로고침</button></div><div id="galleryInfo" class="hint">목록을 불러오는 중…</div><div id="gallery" class="gallery"></div></section>
        <section id="uploadPanel" class="panel"><h2>사진·영상·음악 무선 업로드</h2><p>여러 파일 또는 폴더 전체를 종류별로 선택하세요.</p><p class="hint">사진·영상은 DCIM, 음악은 Music의 Serotonin Image Slider 폴더에 저장됩니다. 앱에서 파일 크기나 전체 용량을 제한하지 않습니다.</p>
        <section style="background:#f1effa;padding:18px;border-radius:20px;margin:18px 0"><h2 style="margin-top:0">슬라이드쇼 리모컨</h2><div id="now">상태 확인 중…</div><div id="modeBadge">시간표 확인 중…</div><div id="controls" style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:12px"><button id="forceStart" onclick="confirmMode('start',this)">▶ 수동 재생</button><button onclick="act('previous',this)">이전</button><button onclick="act('toggle',this)">재생/일시정지</button><button onclick="act('next',this)">다음</button><button onclick="act('hide',this)">숨기기</button><button onclick="act('music_play',this)">음악 재생</button><button onclick="act('music_stop',this)">음악 정지</button><button id="forceStop" onclick="confirmMode('stop',this)">■ 수동 정지</button><button id="rules" onclick="confirmMode('rules',this)">⏰ 자동 운영으로 전환</button></div><p class="hint">수동 재생·수동 정지는 예약 시간표를 적용하지 않으며, 직접 해제하실 때까지 유지됩니다. 시간표대로 운영하시려면 &lsquo;자동 운영으로 전환&rsquo;을 눌러 주십시오.</p><button id="power" class="danger" onclick="toggleOperations()">태블릿의 모든 기능 종료</button><p id="powerHint" class="hint">종료 후에도 이 휴대폰 연결은 유지되어 여기에서 다시 시작할 수 있습니다.</p></section>
        <div class="pickers"><label class="picker">🎞️<br><strong>사진·영상 선택</strong><input id="files" type="file" accept="image/*,video/*" multiple></label><label class="picker">📁<br><strong>사진·영상 폴더</strong><input id="folder" type="file" accept="image/*,video/*" webkitdirectory directory multiple></label><label class="picker">🎵<br><strong>음악 선택</strong><input id="music" type="file" accept="audio/*,.mp3,.m4a,.aac,.flac,.wav,.ogg,.opus,.wma" multiple></label><label class="picker">🎼<br><strong>음악 폴더</strong><input id="musicFolder" type="file" accept="audio/*,.mp3,.m4a,.aac,.flac,.wav,.ogg,.opus,.wma" webkitdirectory directory multiple></label></div><button id="send">선택 항목 업로드</button><button id="cancel" class="danger" disabled>업로드 중지</button><div id="status">사진·영상·음악 또는 폴더를 선택해 주세요.</div></section></main>
        <script>
        const files=document.getElementById('files'),folder=document.getElementById('folder'),music=document.getElementById('music'),musicFolder=document.getElementById('musicFolder'),send=document.getElementById('send'),cancel=document.getElementById('cancel'),status=document.getElementById('status');let selected=[],current=null,stopped=false,uploading=false;
        function selectedFiles(list,kind){const photo=/\.(jpg|jpeg|png|webp|gif|bmp|heic|heif|avif|mp4|m4v|mkv|webm|mov|3gp)$/i,audio=/\.(mp3|m4a|aac|flac|wav|ogg|oga|opus|wma)$/i;selected=Array.from(list).filter(f=>kind==='music'?(f.type.startsWith('audio/')||audio.test(f.name)):(f.type.startsWith('image/')||f.type.startsWith('video/')||photo.test(f.name)));status.textContent=selected.length+'개의 '+(kind==='music'?'음악':'사진·영상')+' 파일이 선택되었습니다.'}
        files.onchange=()=>selectedFiles(files.files,'photo');folder.onchange=()=>selectedFiles(folder.files,'photo');music.onchange=()=>selectedFiles(music.files,'music');musicFolder.onchange=()=>selectedFiles(musicFolder.files,'music');
        function uploadOne(file,index,total){return new Promise((resolve,reject)=>{const xhr=new XMLHttpRequest();current=xhr;xhr.open('POST','/upload?code=$code');xhr.setRequestHeader('X-Filename',encodeURIComponent(file.name));xhr.setRequestHeader('X-Relative-Path',encodeURIComponent(file.webkitRelativePath||file.name));xhr.setRequestHeader('X-Mime',file.type||'application/octet-stream');xhr.upload.onprogress=e=>{const percent=e.lengthComputable?Math.round(e.loaded/e.total*100):0;status.textContent='업로드 중 '+(index+1)+' / '+total+'\n'+(file.webkitRelativePath||file.name)+'\n'+percent+'%'};xhr.onload=()=>xhr.status===200?resolve():reject(new Error('업로드 실패'));xhr.onerror=()=>reject(new Error('네트워크 오류'));xhr.onabort=()=>reject(new Error('사용자가 중지했습니다.'));xhr.send(file)})}
        send.onclick=async()=>{if(!selected.length){status.textContent='업로드할 파일이나 폴더를 선택해 주세요.';return}stopped=false;uploading=true;send.disabled=true;cancel.disabled=false;let ok=0;for(let i=0;i<selected.length;i++){if(stopped)break;try{await uploadOne(selected[i],i,selected.length);ok++}catch(e){status.textContent=e.message;break}}current=null;uploading=false;send.disabled=!operationsEnabled;cancel.disabled=true;if(!stopped&&ok===selected.length)status.textContent='완료: '+ok+'개의 미디어 파일을 저장했습니다. 재생 목록에 자동 반영됩니다.'};
        cancel.onclick=()=>{stopped=true;if(current)current.abort();status.textContent='업로드를 중지했습니다. 완료된 파일은 유지되고 전송 중이던 불완전 파일은 삭제됩니다.'};
        const gallery=document.getElementById('gallery'),galleryInfo=document.getElementById('galleryInfo'),gallerySearch=document.getElementById('gallerySearch');let galleryItems=[];
        function fileSize(value){if(!value)return '';if(value<1048576)return Math.max(1,Math.round(value/1024))+' KB';return (value/1048576).toFixed(1)+' MB'}
        function escapeHtml(value){const box=document.createElement('div');box.textContent=value;return box.innerHTML}
        function renderGallery(){const query=gallerySearch.value.trim().toLowerCase();const shown=galleryItems.filter(x=>!query||x.name.toLowerCase().includes(query));galleryInfo.textContent='전체 '+galleryItems.length+'개 · 표시 '+shown.length+'개';gallery.innerHTML=shown.length?shown.map(x=>'<article class="media"><a href="/media?code=$code&id='+encodeURIComponent(x.id)+'" target="_blank"><img loading="lazy" src="/thumbnail?code=$code&id='+encodeURIComponent(x.id)+'" alt="'+escapeHtml(x.name)+'">'+(x.video?'<span class="play">▶ 영상</span>':'')+'</a><div class="info"><div class="name" title="'+escapeHtml(x.name)+'">'+escapeHtml(x.name)+'</div><div class="meta">'+(x.video?'영상':'사진')+(fileSize(x.size)?' · '+fileSize(x.size):'')+'</div></div><div class="actions"><a href="/media?code=$code&id='+encodeURIComponent(x.id)+'" target="_blank">원본 보기</a><a href="/media?code=$code&id='+encodeURIComponent(x.id)+'&download=1">저장</a></div></article>').join(''):'<div class="empty">표시할 사진이나 영상이 없습니다.</div>'}
        async function loadGallery(){galleryInfo.textContent='태블릿에서 목록을 읽는 중…';gallery.innerHTML='';try{const response=await fetch('/api/gallery?code=$code');if(!response.ok)throw new Error();const data=await response.json();galleryItems=data.items||[];renderGallery()}catch(e){galleryInfo.textContent='목록을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'}}
        gallerySearch.oninput=renderGallery;document.getElementById('galleryReload').onclick=loadGallery;
        async function act(action,button){if(button)button.classList.add('pressed');await fetch('/api/action?code=$code',{method:'POST',headers:{'X-Action':action}});setTimeout(()=>{if(button)button.classList.remove('pressed');refresh()},420)}
        const MODE_NOTICE={
          stop:'수동 정지로 전환할까요?\n\n지금 재생을 멈추고 수동 정지 상태가 됩니다.\n\n이 상태에서는 설정하신 시작 시각이 되어도 사진과 음악이 자동으로 재생되지 않습니다. 예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n다시 시간표대로 운영하시려면 [자동 운영으로 전환]을 눌러 주십시오.',
          start:'수동 재생으로 전환할까요?\n\n지금 바로 재생을 시작하고 수동 재생 상태가 됩니다.\n\n이 상태에서는 설정하신 종료 시각이 지나도 재생이 멈추지 않습니다. 예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n다시 시간표대로 운영하시려면 [자동 운영으로 전환]을 눌러 주십시오.',
          rules:'자동 운영으로 전환할까요?\n\n설정하신 예약 시간표에 따라 자동으로 운영합니다.\n\n현재 시각이 운영 시간 안이면 곧바로 재생을 시작하고, 운영 시간이 아니면 다음 시작 시각까지 기다립니다.'
        };
        async function confirmMode(action,button){if(!confirm(MODE_NOTICE[action]))return;await act(action,button)}
        let operationsEnabled=true;
        async function toggleOperations(){if(operationsEnabled){if(!confirm('태블릿의 재생과 예약 기능을 모두 종료할까요?\n이 연결에서 다시 시작할 수 있습니다.'))return;await act('shutdown')}else await act('restart');setTimeout(refresh,700)}
        async function refresh(){try{const s=await(await fetch('/api/status?code=$code')).json();operationsEnabled=s.operationsEnabled;const slide=s.running?(s.title||'재생 준비 중')+' · '+s.index+'/'+s.total+(s.paused?' · 일시정지':' · 재생 중'):'슬라이드쇼가 실행 중이 아닙니다.';document.getElementById('now').textContent=(operationsEnabled?slide:'모든 재생·예약 기능이 중지되었습니다.')+' · 음악 '+(s.musicPlaying?'재생 중':'정지');const labels={RULES:'⏰ 설정한 시간표로 작동 중',FORCE_RUNNING:s.running?'▶ 강제 재생 중 · 시간 제한 없음':'▶ 강제 시작 요청 중…',FORCE_STOPPED:'■ 강제 종료 상태'};document.getElementById('modeBadge').textContent=labels[s.playbackMode]||'시간표 상태 확인 중';document.querySelectorAll('.activeCommand').forEach(b=>b.classList.remove('activeCommand'));const active=s.playbackMode==='FORCE_RUNNING'&&s.running?'forceStart':s.playbackMode==='FORCE_STOPPED'?'forceStop':s.playbackMode==='RULES'?'rules':'';if(active)document.getElementById(active)?.classList.add('activeCommand');document.getElementById('power').textContent=operationsEnabled?'태블릿의 모든 기능 종료':'태블릿 기능 다시 시작';document.getElementById('powerHint').textContent=operationsEnabled?'종료 후에도 이 휴대폰 연결은 유지되어 여기에서 다시 시작할 수 있습니다.':'원격 연결만 대기 중입니다. 위 버튼으로 즉시 다시 시작할 수 있습니다.';document.querySelectorAll('#controls button').forEach(b=>b.disabled=!operationsEnabled);if(!uploading)send.disabled=!operationsEnabled}catch(e){}}
        loadGallery();refresh();setInterval(refresh,2000);
        </script></body></html>
    """.trimIndent()
}
