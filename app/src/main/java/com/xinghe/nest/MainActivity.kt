package com.xinghe.nest

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)

        val ws: WebSettings = webView.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.allowFileAccess = true
        ws.allowContentAccess = true
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(XingheNativeBridge(), "XingheNative")
        webView.loadUrl("file:///android_asset/index.html")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (this::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    inner class XingheNativeBridge {

        @JavascriptInterface
        fun isNative(): Boolean = true

        @JavascriptInterface
        fun hasStoragePermission(): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }

        @JavascriptInterface
        fun requestStoragePermission() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } else {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ),
                        101
                    )
                }
            }
        }

        @JavascriptInterface
        fun hasAccessibilityPermission(): Boolean = StarAccessibilityService.instance != null

        @JavascriptInterface
        fun openAccessibilitySettings() {
            runOnUiThread {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        private fun resolveSafePath(rawPath: String?): File {
            val root = Environment.getExternalStorageDirectory()
            if (rawPath.isNullOrBlank()) return root
            val p = rawPath.trim()
            return if (p.startsWith("/")) File(p) else File(root, p)
        }

        @JavascriptInterface
        fun listFiles(path: String?): String {
            return try {
                val dir = resolveSafePath(path)
                if (!dir.exists() || !dir.isDirectory) {
                    return JSONObject().put("error", "目录不存在: ${dir.absolutePath}").toString()
                }
                val items = JSONArray()
                val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: emptyList()
                for (f in children.take(100)) {
                    items.put(
                        JSONObject()
                            .put("name", f.name)
                            .put("isDir", f.isDirectory)
                            .put("size", f.length())
                    )
                }
                JSONObject()
                    .put("path", dir.absolutePath)
                    .put("count", items.length())
                    .put("items", items)
                    .toString()
            } catch (e: Exception) {
                JSONObject().put("error", e.message ?: "读取目录失败").toString()
            }
        }

        @JavascriptInterface
        fun readFile(path: String?): String {
            return try {
                val f = resolveSafePath(path)
                if (!f.exists() || !f.isFile) {
                    return JSONObject().put("error", "文件不存在: ${f.absolutePath}").toString()
                }
                val text = f.readText(Charsets.UTF_8)
                JSONObject()
                    .put("path", f.absolutePath)
                    .put("content", text.take(12000))
                    .toString()
            } catch (e: Exception) {
                JSONObject().put("error", e.message ?: "读取文件失败").toString()
            }
        }

        @JavascriptInterface
        fun writeFile(path: String?, content: String?): String {
            return try {
                val f = resolveSafePath(path)
                f.parentFile?.mkdirs()
                f.writeText(content ?: "", Charsets.UTF_8)
                JSONObject().put("ok", true).put("path", f.absolutePath).toString()
            } catch (e: Exception) {
                JSONObject().put("error", e.message ?: "写入文件失败").toString()
            }
        }

        @JavascriptInterface
        fun getScreenUi(): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限，请先在设置中开启「星河小窝 · 手机操控助手」").toString()
            return svc.dumpUiTree()
        }

        @JavascriptInterface
        fun tap(x: Float, y: Float): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限").toString()
            return JSONObject().put("ok", svc.tap(x, y)).toString()
        }

        @JavascriptInterface
        fun clickText(text: String): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限").toString()
            return JSONObject().put("ok", svc.clickByText(text)).toString()
        }

        @JavascriptInterface
        fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Int): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限").toString()
            return JSONObject().put("ok", svc.swipe(x1, y1, x2, y2, durationMs.toLong())).toString()
        }

        @JavascriptInterface
        fun inputText(text: String): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限").toString()
            return JSONObject().put("ok", svc.inputText(text)).toString()
        }

        @JavascriptInterface
        fun pressAction(action: String): String {
            val svc = StarAccessibilityService.instance
                ?: return JSONObject().put("error", "未开启无障碍权限").toString()
            return JSONObject().put("ok", svc.performSystem(action)).toString()
        }

        @JavascriptInterface
        fun openApp(packageName: String): String {
            return try {
                val intent = packageManager.getLaunchIntentForPackage(packageName)
                    ?: return JSONObject().put("error", "未找到应用: $packageName").toString()
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                JSONObject().put("ok", true).put("packageName", packageName).toString()
            } catch (e: Exception) {
                JSONObject().put("error", e.message ?: "启动失败").toString()
            }
        }
    }
}
