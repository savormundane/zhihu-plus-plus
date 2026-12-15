/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.account.webViewFailureObserver
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink

private const val MAIN_ACTIVITY_CLASS = "com.github.zly2006.zhihu.MainActivity"

private fun WebView.navigateInMainActivity(destination: NavDestination, fallbackUri: android.net.Uri) {
    if (this is CustomWebView) {
        onNavigateCallback?.invoke(destination)
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, fallbackUri).setClassName(context, MAIN_ACTIVITY_CLASS)
    context.startActivity(intent)
}

private class UserFilesPathHandler(
    private val context: Context,
) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        // 网页只能访问自定义字体，其他应用私有文件必须保持不可访问。
        if (path != "custom_font") return null
        val file = java.io.File(context.filesDir, "custom_font")
        if (!file.isFile || file.canonicalFile != java.io.File(context.filesDir.canonicalFile, "custom_font")) return null
        val fontName = androidSettingsStore(context).getString("webviewCustomFontName", "")
        val mimeType = if (fontName.endsWith(".otf", ignoreCase = true)) "font/otf" else "font/ttf"
        return WebResourceResponse(
            mimeType,
            null,
            200,
            "OK",
            mapOf("Access-Control-Allow-Origin" to "*"),
            file.inputStream(),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun WebView.setupWebViewClient(onPageFinished: ((String) -> Unit)? = null) {
    setBackgroundColor(Color.TRANSPARENT)
    settings.javaScriptEnabled = true
    val context = this.context
    val account = androidZhihuAccountStore(context).client
    val observeHttpFailure = account.webViewFailureObserver()
    val assetLoader = WebViewAssetLoader
        .Builder()
        .setDomain("zhihu-plus.internal")
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler("/user-files/", UserFilesPathHandler(context))
        .build()

    // 网页控制台、资源地址和服务器错误描述可能含有私密信息，日志只保留定位所需的行号或错误码。
    this.webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                Log.w("WebView-Console", "Script error at line ${consoleMessage.lineNumber()}")
            }
            return true
        }
    }

    this.webViewClient = object : WebViewClientCompat() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            assetLoader.shouldInterceptRequest(request.url)

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceErrorCompat) {
            super.onReceivedError(view, request, error)
            Log.e("WebView-Error", "Resource error ${error.errorCode}")
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            super.onReceivedHttpError(view, request, errorResponse)
            observeHttpFailure(request, errorResponse)
            Log.e("WebView-HTTP-Error", "HTTP ${errorResponse.statusCode}")
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // 正文带有 JS 接口；远程页面交给独立网页宿主，子框架不触发应用导航。
            if (!request.isForMainFrame) return true
            val uri = request.url
            val destination = resolveNavigationUrl(uri.toString())
            if (destination != null) {
                view.navigateInMainActivity(destination, uri)
            } else if (request.hasGesture()) {
                val action = when (uri.scheme?.lowercase()) {
                    "mailto", "sms" -> Intent.ACTION_SENDTO
                    "tel" -> Intent.ACTION_DIAL
                    else -> return true
                }
                runCatching { context.startActivity(Intent(action, uri)) }
                    .onFailure { androidUserMessageSink(context).showShortMessage(WidgetsStrings.noLinkHandler) }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            super.onPageStarted(view, url, favicon)
            if (view is CustomWebView) view.onPageStartedCallback?.invoke()
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)

            if (view is CustomWebView) {
                if (view.htmlClickListener != null) {
                    val clickListenerScript = view.loadJavaScriptFromAssets("click-listener.js")
                    if (clickListenerScript.isNotEmpty()) {
                        view.evaluateJavascript(clickListenerScript, null)
                    }
                }
                val footnoteScript = view.loadJavaScriptFromAssets("footnotes.js")
                if (footnoteScript.isNotEmpty()) {
                    view.evaluateJavascript(footnoteScript, null)
                }
                view.evaluateJavascript(
                    if (view.darkTheme) {
                        "document.body.classList.add('dark-theme');"
                    } else {
                        "document.body.classList.remove('dark-theme');"
                    },
                    null,
                )
                view.injectContentHeightReporter()
            }

            onPageFinished?.invoke(url)
        }
    }
}
