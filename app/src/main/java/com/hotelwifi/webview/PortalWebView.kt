package com.hotelwifi.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * The D-pad-drivable portal browser (SPEC §6). Wraps a [WebView] and drives it with a TV remote in
 * two modes:
 *
 *  - **Focus mode** (default): the WebView's own spatial navigation handles D-pad movement between
 *    focusable DOM elements. On each page load we inject [ASSET_FOCUS_JS] to paint a high-contrast
 *    focus ring and keep the focused element on screen. Injected JS manages focus/styling only —
 *    activation stays native (SPEC §6 hard rule).
 *  - **Cursor mode**: an on-screen pointer moved by the D-pad; OK/DPAD_CENTER dispatches a *real*
 *    touch (down+up) into the WebView at the pointer, for pages hostile to focus traversal.
 *
 * Toggle between modes with the menu/Y button (see [onKeyDownDispatch]).
 *
 * Prototype scope (issue #4): this proves the interaction model. Network binding (SPEC §3) is applied
 * by the host when a portal [android.net.Network] is available; here we only render + drive.
 */
class PortalWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    enum class Mode { FOCUS, CURSOR }

    var mode: Mode = Mode.FOCUS
        private set

    /** Called whenever the mode changes, so the host UI can reflect it. */
    var onModeChanged: ((Mode) -> Unit)? = null

    /** Called when a page finishes loading, with the final URL. */
    var onPageFinished: ((String?) -> Unit)? = null

    val webView: WebView = WebView(context)

    // Virtual cursor state (px, relative to this view).
    private var cursorX = 0f
    private var cursorY = 0f
    private val cursorStep = 60f
    private val cursorRadius = 18f
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD400")
        style = Paint.Style.FILL
    }
    private val cursorRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#000000")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Portals are plain HTTP; allow mixed content so a partly-HTTPS page still loads (SPEC §3).
            @Suppress("DEPRECATION")
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = false // keep navigation inside our WebView

            override fun onPageFinished(view: WebView, url: String?) {
                injectFocusScript()
                // In focus mode the WebView must hold Android focus for its spatial navigation to
                // respond to the D-pad (SPEC §6). Without this, arrow keys go nowhere.
                if (mode == Mode.FOCUS) {
                    webView.requestFocus()
                }
                onPageFinished?.invoke(url)
            }
        }
    }

    init {
        configureWebView()
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        setWillNotDraw(false)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    /** Load [url] over the currently-bound process network (host binds before calling, SPEC §3). */
    fun load(url: String) {
        // Prime the WebView so it finishes reading network/proxy state before the real load (SPEC §3).
        webView.loadData("", "text/html", null)
        webView.loadUrl(url)
    }

    fun setMode(newMode: Mode) {
        if (newMode == mode) return
        mode = newMode
        if (mode == Mode.CURSOR && cursorX == 0f && cursorY == 0f) {
            cursorX = width / 2f
            cursorY = height / 2f
        }
        invalidate()
        onModeChanged?.invoke(mode)
    }

    fun toggleMode() = setMode(if (mode == Mode.FOCUS) Mode.CURSOR else Mode.FOCUS)

    private fun injectFocusScript() {
        val js = runCatching {
            context.assets.open(ASSET_FOCUS_JS).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        webView.evaluateJavascript(js, null)
    }

    /**
     * Central key handling. The host activity forwards key events here (see MainActivity) so we can
     * intercept the mode toggle and, in cursor mode, the D-pad. Returns true if consumed.
     */
    fun onKeyDownDispatch(keyCode: Int, event: KeyEvent): Boolean {
        // Mode toggle: menu or the Y button.
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
            toggleMode()
            return true
        }
        if (mode != Mode.CURSOR) return false // focus mode: let WebView spatial nav handle it

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> moveCursor(-cursorStep, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> moveCursor(cursorStep, 0f)
            KeyEvent.KEYCODE_DPAD_UP -> moveCursor(0f, -cursorStep)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveCursor(0f, cursorStep)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A ->
                tapAtCursor()
            else -> return false
        }
        return true
    }

    private fun moveCursor(dx: Float, dy: Float) {
        cursorX = (cursorX + dx).coerceIn(0f, width.toFloat())
        cursorY = (cursorY + dy).coerceIn(0f, height.toFloat())
        invalidate()
    }

    /** Dispatch a real touch (down then up) into the WebView at the cursor — real, not synthetic-JS. */
    private fun tapAtCursor() {
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cursorX, cursorY, 0)
        val up = MotionEvent.obtain(now, now + 1, MotionEvent.ACTION_UP, cursorX, cursorY, 0)
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (mode == Mode.CURSOR) {
            canvas.drawCircle(cursorX, cursorY, cursorRadius, cursorPaint)
            canvas.drawCircle(cursorX, cursorY, cursorRadius, cursorRing)
        }
    }

    fun canGoBack(): Boolean = webView.canGoBack()
    fun goBack() = webView.goBack()

    companion object {
        const val ASSET_FOCUS_JS = "focus_inject.js"
    }
}
