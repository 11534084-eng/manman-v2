package com.manman.habit

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.exifinterface.media.ExifInterface
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val nativeImagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val dataUrl = processUriToDataUrl(uri)
            if (dataUrl != null) {
                val safeJsonArg = JSONObject.quote(dataUrl)
                webView.evaluateJavascript("if(window.onNativeImagePicked){window.onNativeImagePicked($safeJsonArg);}", null)
            } else {
                Toast.makeText(this, "圖片讀取失敗，請改選其他照片", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        if (result.resultCode == RESULT_OK) {
            val dataUri = result.data?.data
            if (dataUri != null) {
                callback.onReceiveValue(arrayOf(dataUri))
                return@registerForActivityResult
            }
        }
        callback.onReceiveValue(null)
    }

    private fun processUriToDataUrl(uri: Uri): String? {
        return try {
            var rotationDeg = 0f
            contentResolver.openInputStream(uri)?.use { exifStream ->
                val exif = ExifInterface(exifStream)
                rotationDeg = when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 960 || bounds.outHeight / sampleSize > 960) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBmp = contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, decodeOpts)
            } ?: return null

            val orientedBmp = if (rotationDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDeg) }
                val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                if (rotated != rawBmp) rawBmp.recycle()
                rotated
            } else {
                rawBmp
            }

            val maxDim = 480
            val scale = minOf(1f, maxDim.toFloat() / maxOf(orientedBmp.width, orientedBmp.height))
            val targetW = (orientedBmp.width * scale).toInt().coerceAtLeast(1)
            val targetH = (orientedBmp.height * scale).toInt().coerceAtLeast(1)
            val finalBmp = Bitmap.createScaledBitmap(orientedBmp, targetW, targetH, true)
            if (finalBmp != orientedBmp) orientedBmp.recycle()

            val out = ByteArrayOutputStream()
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            finalBmp.recycle()

            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } catch (e: Exception) {
            null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = callback
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    fileChooserLauncher.launch(Intent.createChooser(intent, "選擇習慣底圖"))
                    return true
                }
            }
            addJavascriptInterface(ManManJsBridge(this@MainActivity), "AndroidBridge")
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/app.html")
    }

    override fun onResume() {
        super.onResume()
        webView.evaluateJavascript("if(window.reloadFromNative){window.reloadFromNative();}", null)
    }

    inner class ManManJsBridge(private val ctx: Context) {

        @JavascriptInterface
        fun loadState(): String {
            return HabitStore.getStateJson(ctx)
        }

        @JavascriptInterface
        fun saveState(jsonStr: String) {
            HabitStore.saveStateJson(ctx, jsonStr)
            runOnUiThread {
                HabitWidgetProvider.updateAllWidgets(ctx)
            }
        }

        @JavascriptInterface
        fun pickImageFromGallery() {
            runOnUiThread {
                nativeImagePickerLauncher.launch("image/*")
            }
        }

        @JavascriptInterface
        fun requestPinWidget(habitName: String) {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val manager = AppWidgetManager.getInstance(ctx)
                    val provider = ComponentName(ctx, HabitWidgetProvider::class.java)
                    if (manager.isRequestPinAppWidgetSupported) {
                        manager.requestPinAppWidget(provider, null, null)
                        return@runOnUiThread
                    }
                }
                Toast.makeText(
                    ctx,
                    "請在手機桌面長按空白處 → 小工具 → 新增「慢漫 4×2 習慣打卡」",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        @JavascriptInterface
        fun exportPdfReport() {
            runOnUiThread {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val adapter = webView.createPrintDocumentAdapter("慢漫習慣報表")
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
                printManager.print("慢漫習慣打卡報表", adapter, attrs)
            }
        }
    }
}
