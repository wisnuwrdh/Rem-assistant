package com.ecosystemku.assistant.live2d

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.io.File

interface Live2DStageController {
    fun setExpression(name: String)
    fun playMotion(name: String)
    fun setMouthOpen(level: Float, isSpeaking: Boolean)
    fun triggerNudge()
    fun setBackground(imageUrl: String?, dimAlpha: Float)
    fun setTheme(isLight: Boolean) {}
    fun setCostume(costume: String, modelUrl: String? = null) {}
    fun setParticle(effect: String, density: String) {}
    fun setAmbientMood(mood: String) {}
    fun captureCostumeSnapshot(requestId: String, expectedCostumeId: String) {}
}

interface Live2DStageCallbacks {
    fun onModelReady()
    fun onZoneTapped(zone: String)
    fun onPetTriggered()
    fun onModelError(message: String)
    fun onCostumeSnapshot(requestId: String, costumeId: String, dataUrl: String) {}
}

class WebViewLive2DStageController(
    private val callbacks: Live2DStageCallbacks
) : Live2DStageController {

    private var webView: WebView? = null
    private var isActive = true
    private var pendingBgUrl: String? = null
    private var pendingBgDim: Float = 0.35f
    private var pendingIsLight: Boolean = false
    private var pendingCostumeId: String = "maid"
    private var pendingModelUrl: String? = null
    private var pendingParticleEffect: String = "none"
    private var pendingParticleDensity: String = "medium"
    private var pendingAmbientMood: String = "none"
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Lepas dan hancurkan instance WebView Live2D saat pembersihan lifecycle eksplisit.
     */
    fun destroyWebView() {
        val old = webView ?: return
        webView = null
        isActive = false
        val destroyBlock = {
            runCatching {
                old.stopLoading()
                old.loadUrl("about:blank")
                old.clearHistory()
                old.removeJavascriptInterface("AndroidStageBridge")
                old.destroy()
            }
            Unit
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            destroyBlock()
        } else {
            mainHandler.post(destroyBlock)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(context: Context): WebView {
        // Bersihkan instance lama (mis. saat stage dibuat ulang lewat tombol Muat Ulang)
        webView?.let { old ->
            runCatching {
                old.stopLoading()
                old.removeJavascriptInterface("AndroidStageBridge")
                old.destroy()
            }
        }
        webView = null
        isActive = true

        val wallpaperDir = File(context.filesDir, "stage_wallpaper").apply { mkdirs() }
        val costumesDir = File(context.filesDir, "costumes").apply { mkdirs() }
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .addPathHandler("/wallpaper/", WebViewAssetLoader.InternalStoragePathHandler(context, wallpaperDir))
            .addPathHandler("/costumes/", WebViewAssetLoader.InternalStoragePathHandler(context, costumesDir))
            .build()

        return WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Gunakan warna solid DominantBg agar WebGL canvas tidak hilang
            // akibat bug compositing WebView transparan di dalam Compose AndroidView.
            setBackgroundColor(Color.parseColor(if (pendingIsLight) "#F3F5F8" else "#0F0E0C"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
            }

            addJavascriptInterface(StageJsBridge(callbacks), "AndroidStageBridge")

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    val msg = "${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                    if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        Log.e("Live2DStage", msg)
                    } else {
                        Log.d("Live2DStage", msg)
                    }
                    return super.onConsoleMessage(consoleMessage)
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    val response = assetLoader.shouldInterceptRequest(request.url)
                    if (response != null && request.url.encodedPath?.startsWith("/costumes/") == true) {
                        val headers = HashMap<String, String>(response.responseHeaders.orEmpty())
                        headers["Cache-Control"] = "no-store"
                        response.responseHeaders = headers
                    }
                    return response
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript("window.StageAPI?.setTheme?.($pendingIsLight);", null)
                    view.evaluateJavascript(buildSetCostumeScript(pendingCostumeId, pendingModelUrl), null)
                    val bgExpr = buildSetBackgroundScript(pendingBgUrl, pendingBgDim)
                    view.evaluateJavascript(bgExpr, null)
                    view.evaluateJavascript(buildSetParticleScript(pendingParticleEffect, pendingParticleDensity), null)
                    view.evaluateJavascript(buildSetAmbientMoodScript(pendingAmbientMood), null)
                    if (!isActive) view.evaluateJavascript("window.StageAPI?.pause?.();", null)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        callbacks.onModelError("webview_error: ${error.description}")
                    }
                }

                // Renderer WebView bisa dimatikan sistem saat memori menipis (sering terjadi
                // ketika sub-app berat terbuka). Tanpa override ini, seluruh aplikasi ikut crash.
                override fun onRenderProcessGone(
                    view: WebView,
                    detail: RenderProcessGoneDetail
                ): Boolean {
                    if (webView === view) webView = null
                    runCatching { view.destroy() }
                    callbacks.onModelError("renderer_gone")
                    return true
                }
            }

            val encodedId = android.net.Uri.encode(pendingCostumeId)
            val modelUrlQuery = pendingModelUrl
                ?.takeIf { it.isNotBlank() }
                ?.let { "&modelUrl=${android.net.Uri.encode(it)}" }
                .orEmpty()
            loadUrl("https://appassets.androidplatform.net/assets/live2d/stage.html?costume=$encodedId$modelUrlQuery")
            webView = this
        }
    }

    /** Hentikan render saat stage tertutup sub-app/tab lain, lanjutkan saat terlihat lagi. */
    fun setActive(active: Boolean) {
        if (isActive == active) return
        isActive = active
        val wv = webView ?: return
        wv.post {
            if (active) {
                wv.evaluateJavascript("window.StageAPI?.resume?.();", null)
            } else {
                wv.evaluateJavascript("window.StageAPI?.pause?.();", null)
            }
        }
    }

    override fun setExpression(name: String) {
        evalJs("window.StageAPI?.setExpression(${JSONObject.quote(name)});")
    }

    override fun playMotion(name: String) {
        evalJs("window.StageAPI?.playMotion(${JSONObject.quote(name)});")
    }

    override fun setMouthOpen(level: Float, isSpeaking: Boolean) {
        val clamped = level.coerceIn(0f, 1f)
        evalJs("window.StageAPI?.setMouthOpen($clamped, $isSpeaking);")
    }

    override fun triggerNudge() {
        evalJs("window.StageAPI?.triggerNudge?.();")
    }

    override fun setBackground(imageUrl: String?, dimAlpha: Float) {
        val clampedDim = dimAlpha.coerceIn(0f, 0.85f)
        pendingBgUrl = imageUrl
        pendingBgDim = clampedDim
        evalJs(buildSetBackgroundScript(imageUrl, clampedDim))
    }

    override fun setTheme(isLight: Boolean) {
        pendingIsLight = isLight
        val wv = webView ?: return
        wv.post {
            wv.setBackgroundColor(Color.parseColor(if (isLight) "#F3F5F8" else "#0F0E0C"))
            wv.evaluateJavascript("window.StageAPI?.setTheme?.($isLight);", null)
        }
    }

    override fun setCostume(costume: String, modelUrl: String?) {
        val normalizedId = costume.trim().ifBlank { "maid" }
        val normalizedUrl = modelUrl?.trim()?.takeIf { it.isNotEmpty() }
        pendingCostumeId = normalizedId
        pendingModelUrl = normalizedUrl
        evalJs(buildSetCostumeScript(normalizedId, normalizedUrl))
    }

    override fun setParticle(effect: String, density: String) {
        val cleanEffect = StageParticleEffect.fromIdOrDefault(effect).id
        val cleanDensity = StageParticleDensity.fromIdOrDefault(density).id
        pendingParticleEffect = cleanEffect
        pendingParticleDensity = cleanDensity
        evalJs(buildSetParticleScript(cleanEffect, cleanDensity))
    }

    override fun setAmbientMood(mood: String) {
        val cleanMood = mood.trim().lowercase().ifBlank { "none" }
        pendingAmbientMood = cleanMood
        evalJs(buildSetAmbientMoodScript(cleanMood))
    }

    override fun captureCostumeSnapshot(requestId: String, expectedCostumeId: String) {
        val wv = webView
        if (wv == null) {
            mainHandler.post { callbacks.onCostumeSnapshot(requestId, expectedCostumeId, "") }
            return
        }
        val reqQuoted = JSONObject.quote(requestId)
        val expQuoted = JSONObject.quote(expectedCostumeId)
        val script = "if (window.StageAPI && typeof window.StageAPI.captureCostumeSnapshot === 'function') { " +
            "window.StageAPI.captureCostumeSnapshot($reqQuoted, $expQuoted); " +
            "} else { " +
            "window.AndroidStageBridge?.onCostumeSnapshot?.($reqQuoted, $expQuoted, ''); " +
            "}"
        wv.post { wv.evaluateJavascript(script, null) }
    }

    private fun buildSetCostumeScript(costumeId: String, modelUrl: String?): String {
        val urlArg = if (modelUrl.isNullOrBlank()) "null" else JSONObject.quote(modelUrl)
        return "window.StageAPI?.setCostume?.(${JSONObject.quote(costumeId)}, $urlArg);"
    }

    private fun buildSetBackgroundScript(imageUrl: String?, dimAlpha: Float): String {
        val urlArg = if (imageUrl.isNullOrBlank()) "null" else JSONObject.quote(imageUrl)
        return "window.StageAPI?.setBackground?.($urlArg, $dimAlpha);"
    }

    private fun buildSetParticleScript(effect: String, density: String): String {
        return "window.StageAPI?.setParticle?.(${JSONObject.quote(effect)}, ${JSONObject.quote(density)});"
    }

    private fun buildSetAmbientMoodScript(mood: String): String {
        return "window.StageAPI?.setAmbientMood?.(${JSONObject.quote(mood)});"
    }

    private fun evalJs(script: String) {
        val wv = webView ?: return
        wv.post { wv.evaluateJavascript(script, null) }
    }

    private class StageJsBridge(
        private val callbacks: Live2DStageCallbacks
    ) {
        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

        @JavascriptInterface
        fun onModelReady() {
            mainHandler.post { callbacks.onModelReady() }
        }

        @JavascriptInterface
        fun onZoneTapped(zone: String) {
            mainHandler.post { callbacks.onZoneTapped(zone) }
        }

        @JavascriptInterface
        fun onPetTriggered() {
            mainHandler.post { callbacks.onPetTriggered() }
        }

        @JavascriptInterface
        fun onModelError(message: String) {
            mainHandler.post { callbacks.onModelError(message) }
        }

        @JavascriptInterface
        fun onCostumeSnapshot(requestId: String, costumeId: String, dataUrl: String) {
            mainHandler.post { callbacks.onCostumeSnapshot(requestId, costumeId, dataUrl) }
        }
    }
}
