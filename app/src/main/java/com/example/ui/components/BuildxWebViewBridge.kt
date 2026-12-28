package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.data.AiChatHelpers
import com.example.util.ApkBinaryPatcher
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

data class PreviewPermissionInfo(
    val permission: String,
    val shortLabel: String,
    val isRuntime: Boolean,
    val isGranted: Boolean
)

class BuildxPreviewHost(
    private val context: Context,
    private val requestRuntimePermissions: (permissions: Array<String>, onResult: (Map<String, Boolean>) -> Unit) -> Unit,
    private val launchFileChooser: (mimeType: String, callback: ValueCallback<Array<Uri>>) -> Unit,
    private val onProgressChanged: (Int) -> Unit = {},
    private val onJsError: (String) -> Unit = {}
) {
    companion object {
        const val VIRTUAL_HOST = "app.buildx.local"
        const val VIRTUAL_ORIGIN = "https://$VIRTUAL_HOST/"

        private val DANGEROUS_PERMS = setOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        fun inspectPermissions(context: Context, rawPerms: List<String>): List<PreviewPermissionInfo> {
            return rawPerms.distinct().map { perm ->
                val isRuntime = perm in DANGEROUS_PERMS
                val granted = if (isRuntime) {
                    ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                PreviewPermissionInfo(
                    permission = perm,
                    shortLabel = perm.substringAfterLast('.'),
                    isRuntime = isRuntime,
                    isGranted = granted
                )
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeSpeechId: String = ""
    private var activeSpeechLang: String = "en-US"
    private var activeSpeechContinuous: Boolean = false
    private var activeSpeechInterim: Boolean = false
    private var speechManualStop: Boolean = false
    private var speechListening: Boolean = false

    @Volatile
    private var currentHtmlDocument: String = ""

    @Volatile
    private var extraAssetBytes: Map<String, ByteArray> = emptyMap()

    private var boundWebView: WebView? = null

    fun setCurrentHtml(html: String) {
        currentHtmlDocument = injectBridgeScript(html)
    }

    fun setExtraAssets(assets: Map<String, ByteArray>) {
        val normalized = HashMap<String, ByteArray>(assets.size)
        for ((k, v) in assets) {
            val clean = k.replace('\\', '/').trim().trimStart('/')
            if (clean.isNotBlank()) normalized[clean] = v
        }
        extraAssetBytes = normalized
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    fun createConfiguredWebView(): WebView {
        val wv = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(AndroidColor.WHITE)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
            }

            addJavascriptInterface(NativeJsBridge(), "__BuildxNative")

            setDownloadListener { url, _, contentDisposition, mimetype, _ ->
                if (!url.isNullOrBlank() && url.startsWith("data:")) {
                    val fileName = URLUtil.guessFileName("download", contentDisposition, mimetype)
                    saveDataUrlToDevice(url, fileName)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onProgressChanged(newProgress.coerceIn(0, 100))
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    mainHandler.post { handleWebPermissionRequest(request) }
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    if (callback == null) return
                    val perms = arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    requestRuntimePermissions(perms) {
                        val ok = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
                            hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                        callback.invoke(origin, ok, false)
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    val accepts = fileChooserParams?.acceptTypes
                    val mime = accepts?.firstOrNull { !it.isNullOrBlank() }?.trim() ?: "*/*"
                    launchFileChooser(mime, filePathCallback)
                    return true
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        val msg = consoleMessage.message().orEmpty().trim()
                        if (msg.isNotBlank() && !msg.contains("favicon", ignoreCase = true)) {
                            val line = if (consoleMessage.lineNumber() > 0) " (line ${consoleMessage.lineNumber()})" else ""
                            onJsError("$msg$line".take(180))
                        }
                    }
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (uri.scheme.equals("https", ignoreCase = true) &&
                        uri.host.equals(VIRTUAL_HOST, ignoreCase = true)
                    ) {
                        val path = uri.path.orEmpty()
                        val rel = path.trimStart('/')
                        if (rel.isEmpty() || rel == "index.html") {
                            val bytes = currentHtmlDocument.toByteArray(StandardCharsets.UTF_8)
                            val headers = mapOf(
                                "Cache-Control" to "no-store",
                                "X-Content-Type-Options" to "nosniff"
                            )
                            return WebResourceResponse(
                                "text/html",
                                "UTF-8",
                                200,
                                "OK",
                                headers,
                                ByteArrayInputStream(bytes)
                            )
                        }
                        val assetData = extraAssetBytes[rel]
                            ?: extraAssetBytes.entries.firstOrNull { it.key.equals(rel, ignoreCase = true) }?.value
                        if (assetData != null) {
                            val ext = rel.substringAfterLast('.', "").lowercase(Locale.US)
                            val mime = when (ext) {
                                "html", "htm" -> "text/html"
                                "js", "mjs" -> "application/javascript"
                                "css" -> "text/css"
                                "json" -> "application/json"
                                "svg" -> "image/svg+xml"
                                "png" -> "image/png"
                                "jpg", "jpeg" -> "image/jpeg"
                                "webp" -> "image/webp"
                                "woff2" -> "font/woff2"
                                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                            }
                            return WebResourceResponse(
                                mime,
                                if (mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json") "UTF-8" else null,
                                200,
                                "OK",
                                mapOf("Cache-Control" to "no-store"),
                                ByteArrayInputStream(assetData)
                            )
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                    val host = uri.host?.lowercase(Locale.US).orEmpty()
                    if (scheme == "https" && host == VIRTUAL_HOST) return false
                    if (scheme == "file" || scheme == "content" || scheme == "view-source") return true
                    if (scheme == "http" || scheme == "https") {
                        runCatching {
                            val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        }
                        return true
                    }
                    return true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            error?.description?.toString().orEmpty()
                        } else {
                            ""
                        }
                        if (desc.isNotBlank()) {
                            onJsError(desc.take(180))
                        }
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        onJsError("App preview renderer reset. Tap Reload.")
                        return true
                    }
                    return super.onRenderProcessGone(view, detail)
                }
            }
        }
        boundWebView = wv
        return wv
    }

    fun loadHtml(view: WebView, preparedHtml: String) {
        setCurrentHtml(preparedHtml)
        view.loadDataWithBaseURL(
            VIRTUAL_ORIGIN,
            currentHtmlDocument,
            "text/html",
            "UTF-8",
            "${VIRTUAL_ORIGIN}index.html"
        )
    }

    fun destroy() {
        mainHandler.post {
            speechRecognizer?.runCatching { destroy() }
            speechRecognizer = null
        }
        boundWebView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            removeAllViews()
            destroy()
        }
        boundWebView = null
    }

    private fun handleWebPermissionRequest(request: PermissionRequest) {
        val resources = request.resources ?: emptyArray()
        if (resources.isEmpty()) {
            request.deny()
            return
        }
        val needed = buildList {
            for (r in resources) {
                when (r) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> if (!hasPermission(Manifest.permission.CAMERA)) add(Manifest.permission.CAMERA)
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> if (!hasPermission(Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        val grantMatching: () -> Unit = {
            val granted = resources.filter { r ->
                when (r) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> hasPermission(Manifest.permission.CAMERA)
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> hasPermission(Manifest.permission.RECORD_AUDIO)
                    else -> true
                }
            }.toTypedArray()
            if (granted.isNotEmpty()) request.grant(granted) else request.deny()
        }
        if (needed.isEmpty()) {
            grantMatching()
        } else {
            requestRuntimePermissions(needed.toTypedArray()) { grantMatching() }
        }
    }

    private fun hasPermission(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    private inner class NativeJsBridge {
        @JavascriptInterface
        fun copyText(text: String?): Boolean {
            return try {
                val cm = context.getSystemService(ClipboardManager::class.java) ?: return false
                cm.setPrimaryClip(ClipData.newPlainText("Buildx", text.orEmpty()))
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun readText(): String {
            return try {
                val cm = context.getSystemService(ClipboardManager::class.java) ?: return ""
                val clip = cm.primaryClip ?: return ""
                if (clip.itemCount == 0) return ""
                clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            } catch (_: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun saveDataUrl(dataUrl: String?, filename: String?) {
            if (!dataUrl.isNullOrBlank()) {
                saveDataUrlToDevice(dataUrl, filename.orEmpty())
            }
        }

        @JavascriptInterface
        fun startSpeech(id: String?, lang: String?, continuous: Boolean, interimResults: Boolean) {
            mainHandler.post {
                beginSpeechRecognition(
                    id = id.orEmpty(),
                    lang = lang?.trim()?.ifBlank { "en-US" } ?: "en-US",
                    continuous = continuous,
                    interim = interimResults
                )
            }
        }

        @JavascriptInterface
        fun stopSpeech(id: String?) {
            mainHandler.post { finishSpeechRecognition(aborted = false) }
        }

        @JavascriptInterface
        fun abortSpeech(id: String?) {
            mainHandler.post { finishSpeechRecognition(aborted = true) }
        }
    }

    private fun beginSpeechRecognition(id: String, lang: String, continuous: Boolean, interim: Boolean) {
        activeSpeechId = id
        activeSpeechLang = lang
        activeSpeechContinuous = continuous
        activeSpeechInterim = interim
        speechManualStop = false

        val launchBlock = {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                dispatchSpeechError(activeSpeechId, "not-allowed")
                dispatchSpeechEnd(activeSpeechId)
            } else if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                dispatchSpeechError(activeSpeechId, "service-not-allowed")
                dispatchSpeechEnd(activeSpeechId)
            } else {
                startSpeechInternal()
            }
        }

        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            launchBlock()
        } else {
            requestRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO)) {
                launchBlock()
            }
        }
    }

    private fun startSpeechInternal() {
        try {
            speechRecognizer?.runCatching { destroy() }
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (!speechListening) {
                        speechListening = true
                        dispatchSpeechEvent(activeSpeechId, "start", "{}")
                    }
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (speechManualStop) {
                        speechListening = false
                        dispatchSpeechEnd(activeSpeechId)
                        return
                    }
                    if (activeSpeechContinuous &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    ) {
                        mainHandler.postDelayed({
                            if (!speechManualStop && activeSpeechContinuous) startSpeechInternal()
                        }, 150)
                        return
                    }
                    speechListening = false
                    dispatchSpeechError(activeSpeechId, mapSpeechError(error))
                    dispatchSpeechEnd(activeSpeechId)
                }

                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (text.isNotEmpty()) {
                        dispatchSpeechResult(activeSpeechId, text, true)
                    }
                    if (activeSpeechContinuous && !speechManualStop) {
                        mainHandler.postDelayed({
                            if (!speechManualStop && activeSpeechContinuous) startSpeechInternal()
                        }, 150)
                    } else {
                        speechListening = false
                        dispatchSpeechEnd(activeSpeechId)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!activeSpeechInterim) return
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (text.isNotEmpty()) {
                        dispatchSpeechResult(activeSpeechId, text, false)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeSpeechLang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, activeSpeechInterim)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            speechListening = false
            dispatchSpeechError(activeSpeechId, "audio-capture")
            dispatchSpeechEnd(activeSpeechId)
        }
    }

    private fun finishSpeechRecognition(aborted: Boolean) {
        speechManualStop = true
        speechListening = false
        speechRecognizer?.runCatching {
            if (aborted) cancel() else stopListening()
        }
        dispatchSpeechEnd(activeSpeechId)
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not-allowed"
        SpeechRecognizer.ERROR_AUDIO -> "audio-capture"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network"
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no-speech"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "language-not-supported"
        else -> "aborted"
    }

    private fun dispatchSpeechEnd(id: String) = dispatchSpeechEvent(id, "end", "{}")
    private fun dispatchSpeechError(id: String, err: String) =
        dispatchSpeechEvent(id, "error", "{\"error\":${JSONObject.quote(err)}}")

    private fun dispatchSpeechResult(id: String, transcript: String, isFinal: Boolean) =
        dispatchSpeechEvent(
            id,
            "result",
            "{\"transcript\":${JSONObject.quote(transcript)},\"isFinal\":$isFinal}"
        )

    private fun dispatchSpeechEvent(id: String, type: String, payloadJson: String) {
        val wv = boundWebView ?: return
        if (id.isBlank()) return
        val js = "window.__bxSpeechEvent&&window.__bxSpeechEvent(${JSONObject.quote(id)},${JSONObject.quote(type)},$payloadJson);"
        mainHandler.post {
            boundWebView?.takeIf { it == wv }?.evaluateJavascript(js, null)
        }
    }

    private fun saveDataUrlToDevice(dataUrl: String, suggestedName: String) {
        try {
            val comma = dataUrl.indexOf(',')
            if (comma <= 5) return
            val meta = dataUrl.substring(5, comma)
            val payload = dataUrl.substring(comma + 1)
            val mime = meta.split(';')[0].ifBlank { "application/octet-stream" }
            val isBase64 = meta.contains(";base64", ignoreCase = true)
            val bytes = if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                Uri.decode(payload).toByteArray(StandardCharsets.UTF_8)
            }

            var cleanName = suggestedName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "buildx_${System.currentTimeMillis()}" }
            if (!cleanName.contains('.')) {
                cleanName += when {
                    mime.contains("png") -> ".png"
                    mime.contains("jpeg") || mime.contains("jpg") -> ".jpg"
                    mime.contains("webp") -> ".webp"
                    else -> ".bin"
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val isImage = mime.startsWith("image/")
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isImage) "${Environment.DIRECTORY_PICTURES}/Buildx" else "${Environment.DIRECTORY_DOWNLOADS}/Buildx"
                    )
                }
                val collection = if (isImage) {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    mainHandler.post {
                        Toast.makeText(context, "Saved $cleanName", Toast.LENGTH_SHORT).show()
                    }
                    return
                }
            }

            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(File(dir, cleanName)).use { it.write(bytes) }
            mainHandler.post {
                Toast.makeText(context, "Saved $cleanName", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            mainHandler.post {
                Toast.makeText(context, "Could not save download", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun injectBridgeScript(html: String): String {
        if (html.contains("__buildxBridgeInstalled")) return html
        val script = """
            <script>(function(){
            if(window.__buildxBridgeInstalled)return;
            window.__buildxBridgeInstalled=true;
            var N=window.__BuildxNative;
            try{
              var origClip=navigator.clipboard||{};
              var clipShim={
                writeText:function(txt){
                  return new Promise(function(resolve,reject){
                    try{
                      var s=(txt===undefined||txt===null)?'':String(txt);
                      if(N&&N.copyText(s)){resolve();}
                      else if(origClip.writeText){origClip.writeText(s).then(resolve,reject);}
                      else{reject(new Error('Clipboard unavailable'));}
                    }catch(e){reject(e);}
                  });
                },
                readText:function(){
                  return Promise.resolve((N&&N.readText)?String(N.readText()||''):'');
                }
              };
              try{Object.defineProperty(navigator,'clipboard',{value:clipShim,configurable:true});}catch(_){navigator.clipboard=clipShim;}
            }catch(_){}
            try{
              var origExec=document.execCommand?document.execCommand.bind(document):null;
              document.execCommand=function(cmd,showUI,val){
                if(String(cmd||'').toLowerCase()==='copy'&&N){
                  var txt='';
                  var ae=document.activeElement;
                  if(ae&&typeof ae.value==='string'){
                    var st=ae.selectionStart,en=ae.selectionEnd;
                    txt=(typeof st==='number'&&typeof en==='number'&&en>st)?ae.value.slice(st,en):ae.value;
                  }
                  if(!txt&&window.getSelection){txt=String(window.getSelection()||'');}
                  if(txt&&N.copyText(txt))return true;
                }
                return origExec?origExec(cmd,showUI,val):false;
              };
            }catch(_){}
            try{
              var _speechMap={},_speechSeq=1;
              window.__bxSpeechEvent=function(id,type,payload){
                var rec=_speechMap[id];if(!rec)return;
                if(type==='start'){rec._started=true;if(typeof rec.onstart==='function')try{rec.onstart({});}catch(_){}}
                else if(type==='result'){
                  var t=(payload&&payload.transcript)?String(payload.transcript):'';
                  var isF=Boolean(payload&&payload.isFinal);
                  var ev={resultIndex:0,results:[{0:{transcript:t,confidence:0.95},isFinal:isF,length:1}]};
                  if(typeof rec.onresult==='function')try{rec.onresult(ev);}catch(_){}
                }else if(type==='error'){
                  var err=(payload&&payload.error)?String(payload.error):'aborted';
                  if(typeof rec.onerror==='function')try{rec.onerror({error:err,message:err});}catch(_){}
                }else if(type==='end'){
                  rec._started=false;if(typeof rec.onend==='function')try{rec.onend({});}catch(_){}
                }
              };
              function NativeSpeechRecognition(){
                this._id='sr_'+(_speechSeq++);
                this.lang='en-US';this.continuous=false;this.interimResults=false;this.maxAlternatives=1;this._started=false;
                _speechMap[this._id]=this;
              }
              NativeSpeechRecognition.prototype.start=function(){
                if(!N||!N.startSpeech)throw new Error('Speech service unavailable');
                _speechMap[this._id]=this;
                N.startSpeech(this._id,String(this.lang||'en-US'),Boolean(this.continuous),Boolean(this.interimResults));
              };
              NativeSpeechRecognition.prototype.stop=function(){if(N&&N.stopSpeech)N.stopSpeech(this._id);};
              NativeSpeechRecognition.prototype.abort=function(){if(N&&N.abortSpeech)N.abortSpeech(this._id);};
              if(!window.SpeechRecognition)window.SpeechRecognition=NativeSpeechRecognition;
              if(!window.webkitSpeechRecognition)window.webkitSpeechRecognition=NativeSpeechRecognition;
            }catch(_){}
            document.addEventListener('click',function(e){
              try{
                var a=e.target&&e.target.closest?e.target.closest('a[download]'):null;
                if(!a)return;
                var href=a.getAttribute('href')||'';
                var fname=a.getAttribute('download')||'download';
                if(href.indexOf('data:')===0&&N&&N.saveDataUrl){e.preventDefault();N.saveDataUrl(href,fname);}
                else if(href.indexOf('blob:')===0&&N&&N.saveDataUrl){
                  e.preventDefault();
                  fetch(href).then(function(r){return r.blob();}).then(function(b){
                    var fr=new FileReader();
                    fr.onloadend=function(){if(fr.result)N.saveDataUrl(String(fr.result),fname);};
                    fr.readAsDataURL(b);
                  }).catch(function(){});
                }
              }catch(_){}
            },true);
            })();</script>
        """.trimIndent()

        val lower = html.lowercase(Locale.US)
        val headIdx = lower.indexOf("<head")
        if (headIdx >= 0) {
            val gt = html.indexOf('>', headIdx)
            if (gt >= 0) {
                return html.substring(0, gt + 1) + script + html.substring(gt + 1)
            }
        }
        val htmlIdx = lower.indexOf("<html")
        if (htmlIdx >= 0) {
            val gt = html.indexOf('>', htmlIdx)
            if (gt >= 0) {
                return html.substring(0, gt + 1) + "<head>" + script + "</head>" + html.substring(gt + 1)
            }
        }
        return script + html
    }
}

@Stable
class BuildxPreviewController(
    val webView: WebView,
    private val host: BuildxPreviewHost,
    private val context: Context,
    private val permissionLauncher: ActivityResultLauncher<Array<String>>,
    private val onSetPendingPermCallback: (((Map<String, Boolean>) -> Unit)?) -> Unit
) {
    var loadProgress by mutableIntStateOf(15)
        internal set
    var jsErrorText by mutableStateOf<String?>(null)
        internal set
    var permissionStatuses by mutableStateOf<List<PreviewPermissionInfo>>(emptyList())
        internal set
    private var reloadNonce by mutableIntStateOf(0)
    private var lastLoadedTag: String? = null
    private var lastHtmlCode: String = ""
    private var lastExtraAssets: Map<String, ByteArray> = emptyMap()
    private var activeTrackedPerms: List<String> = emptyList()

    fun updateTrackedPermissions(rawPerms: List<String>) {
        activeTrackedPerms = rawPerms.distinct()
        refreshPermissions()
    }

    fun refreshPermissions() {
        permissionStatuses = BuildxPreviewHost.inspectPermissions(context, activeTrackedPerms)
    }

    fun loadDocument(htmlCode: String, extraAssets: Map<String, ByteArray> = emptyMap()) {
        lastHtmlCode = htmlCode
        lastExtraAssets = extraAssets
        val prepared = AiChatHelpers.prepareHtmlForPreview(htmlCode, extraAssets)
        val assetsHash = extraAssets.entries
            .sortedBy { it.key }
            .fold(17) { acc, (k, v) -> 31 * (31 * acc + k.hashCode()) + v.contentHashCode() }
        val tagKey = "${prepared.hashCode()}_${extraAssets.size}_${assetsHash}_$reloadNonce"
        if (lastLoadedTag != tagKey) {
            lastLoadedTag = tagKey
            jsErrorText = null
            loadProgress = 15
            host.setExtraAssets(extraAssets)
            host.loadHtml(webView, prepared)
        }
    }

    fun reload() {
        lastLoadedTag = null
        jsErrorText = null
        loadProgress = 15
        reloadNonce++
        if (lastHtmlCode.isNotEmpty() || lastExtraAssets.isNotEmpty()) {
            loadDocument(lastHtmlCode, lastExtraAssets)
        }
    }

    fun dismissError() {
        jsErrorText = null
    }

    fun destroy() {
        host.destroy()
    }

    fun requestPermissions(perms: List<String>) {
        val runtimeNeeded = perms.filter {
            it == Manifest.permission.CAMERA ||
                it == Manifest.permission.RECORD_AUDIO ||
                it == Manifest.permission.ACCESS_FINE_LOCATION ||
                it == Manifest.permission.ACCESS_COARSE_LOCATION
        }.distinct()
        if (runtimeNeeded.isEmpty()) {
            refreshPermissions()
            return
        }
        onSetPendingPermCallback {
            refreshPermissions()
        }
        permissionLauncher.launch(runtimeNeeded.toTypedArray())
    }
}

@Composable
fun rememberBuildxPreviewController(
    htmlCode: String,
    extraAssets: Map<String, ByteArray> = emptyMap(),
    declaredPermissions: List<String> = emptyList()
): BuildxPreviewController {
    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingPermCallback by remember { mutableStateOf<((Map<String, Boolean>) -> Unit)?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val controllerRef = remember { arrayOfNulls<BuildxPreviewController>(1) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        pendingPermCallback?.invoke(results)
        pendingPermCallback = null
        controllerRef[0]?.refreshPermissions()
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        if (cb != null) {
            val data = result.data
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            cb.onReceiveValue(uris)
        }
    }

    val controller = remember(context) {
        lateinit var ctrl: BuildxPreviewController
        val host = BuildxPreviewHost(
            context = context,
            requestRuntimePermissions = { perms, onResult ->
                pendingPermCallback = { map ->
                    onResult(map)
                    ctrl.refreshPermissions()
                }
                permissionLauncher.launch(perms)
            },
            launchFileChooser = { mime, callback ->
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = callback
                val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = mime.ifBlank { "*/*" }
                }
                fileChooserLauncher.launch(Intent.createChooser(pick, "Select file"))
            },
            onProgressChanged = { pct ->
                ctrl.loadProgress = pct
            },
            onJsError = { err ->
                ctrl.jsErrorText = err
            }
        )
        val wv = host.createConfiguredWebView()
        ctrl = BuildxPreviewController(
            webView = wv,
            host = host,
            context = context,
            permissionLauncher = permissionLauncher,
            onSetPendingPermCallback = { cb -> pendingPermCallback = cb }
        )
        controllerRef[0] = ctrl
        ctrl
    }

    val mergedPerms = remember(htmlCode, extraAssets, declaredPermissions) {
        val sourceScan = buildString {
            appendLine(htmlCode)
            extraAssets.forEach { (path, bytes) ->
                val lower = path.lowercase(Locale.US)
                if (lower.endsWith(".html") || lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".json")) {
                    appendLine(bytes.toString(StandardCharsets.UTF_8))
                }
            }
        }
        ApkBinaryPatcher.normalizePermissions(
            declaredPermissions + ApkBinaryPatcher.detectPermissionsFromHtml(sourceScan)
        )
    }

    LaunchedEffect(mergedPerms) {
        controller.updateTrackedPermissions(mergedPerms)
    }

    DisposableEffect(controller) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            pendingPermCallback = null
            controller.destroy()
        }
    }

    return controller
}
