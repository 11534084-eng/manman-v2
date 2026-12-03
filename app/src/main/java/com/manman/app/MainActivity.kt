package com.manman.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingEnableNotif = false
    private var pendingNativePhotoTarget = "new"

    private val nativePhotoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
        val saved = HabitPrefs.savePhotoFromUri(this, uri)
        if (saved != null) {
            val (photoId, dataUrl) = saved
            HabitWidgetProvider.refreshAll(this)
            val payload = JSONObject().apply {
                put("target", pendingNativePhotoTarget)
                put("id", photoId)
                put("dataUrl", dataUrl)
            }.toString()
            runOnUiThread {
                if (::webView.isInitialized) {
                    webView.evaluateJavascript(
                        "window.onNativePhotoPicked && window.onNativePhotoPicked($payload);",
                        null
                    )
                }
            }
        } else {
            Toast.makeText(this, "圖片讀取失敗，請換一張圖片試試", Toast.LENGTH_SHORT).show()
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            when {
                data?.data != null -> arrayOf(data.data!!)
                data?.clipData != null -> Array(data.clipData!!.itemCount) { i ->
                    data.clipData!!.getItemAt(i).uri
                }
                else -> null
            }
        } else null
        callback.onReceiveValue(uris)
        filePathCallback = null
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val activityGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            grants[Manifest.permission.ACTIVITY_RECOGNITION] == true ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        } else true

        if (pendingEnableNotif) {
            pendingEnableNotif = false
            if (activityGranted) {
                startStepServiceInternal()
            } else {
                StepPrefs.setNotifEnabled(this, false)
                Toast.makeText(this, "需要體能活動權限才能在通知列計步喔", Toast.LENGTH_SHORT).show()
                pushNotifStateToWeb(false)
            }
        }
    }

    private val stepUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val steps = intent?.getIntExtra(StepCounterService.EXTRA_STEPS, StepPrefs.getTodaySteps(this@MainActivity))
                ?: StepPrefs.getTodaySteps(this@MainActivity)
            pushStepsToWeb(steps)
        }
    }

    private val widgetCheckInReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            pullWidgetCheckInsIntoWeb()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
            }
            overScrollMode = WebView.OVER_SCROLL_NEVER
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    pushStepsToWeb(StepPrefs.getTodaySteps(this@MainActivity))
                    pushNotifStateToWeb(StepPrefs.isNotifEnabled(this@MainActivity))
                    pullWidgetCheckInsIntoWeb()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        type = "image/*"
                    }
                    return try {
                        fileChooserLauncher.launch(intent)
                        true
                    } catch (_: Exception) {
                        this@MainActivity.filePathCallback = null
                        false
                    }
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(typeof window.handleAndroidBack === 'function') ? window.handleAndroidBack() : false"
                ) { result ->
                    if (result != "true") {
                        finish()
                    }
                }
            }
        })

        if (StepPrefs.isNotifEnabled(this)) {
            requestStepPermissionsAndStart()
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            stepUpdateReceiver,
            IntentFilter(StepCounterService.ACTION_STEPS_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            widgetCheckInReceiver,
            IntentFilter(HabitPrefs.ACTION_WIDGET_CHECKIN),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        pushStepsToWeb(StepPrefs.getTodaySteps(this))
        pullWidgetCheckInsIntoWeb()
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(stepUpdateReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(widgetCheckInReceiver)
        } catch (_: Exception) {
        }
    }

    private fun pushStepsToWeb(steps: Int) {
        runOnUiThread {
            if (::webView.isInitialized) {
                webView.evaluateJavascript("window.onNativeStepsUpdated && window.onNativeStepsUpdated($steps);", null)
            }
        }
    }

    private fun pushNotifStateToWeb(enabled: Boolean) {
        runOnUiThread {
            if (::webView.isInitialized) {
                webView.evaluateJavascript("window.onNativeNotifUpdated && window.onNativeNotifUpdated($enabled);", null)
            }
        }
    }

    private fun pullWidgetCheckInsIntoWeb() {
        runOnUiThread {
            if (::webView.isInitialized) {
                webView.evaluateJavascript("window.onNativeWidgetSync && window.onNativeWidgetSync();", null)
            }
        }
    }

    private fun requestStepPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            startStepServiceInternal()
        } else {
            pendingEnableNotif = true
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startStepServiceInternal() {
        StepPrefs.setNotifEnabled(this, true)
        try {
            val intent = Intent(this, StepCounterService::class.java)
            ContextCompat.startForegroundService(this, intent)
        } catch (_: Exception) {
        }
        StepWidgetProvider.refreshAll(this)
        pushNotifStateToWeb(true)
    }

    private fun stopStepServiceInternal() {
        StepPrefs.setNotifEnabled(this, false)
        stopService(Intent(this, StepCounterService::class.java))
        StepWidgetProvider.refreshAll(this)
        pushNotifStateToWeb(false)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun getTodaySteps(): Int = StepPrefs.getTodaySteps(this@MainActivity)

        @JavascriptInterface
        fun getStepHistoryJson(): String = StepPrefs.getHistoryJson(this@MainActivity)

        @JavascriptInterface
        fun getStepGoal(): Int = StepPrefs.getStepGoal(this@MainActivity)

        @JavascriptInterface
        fun setStepGoal(goal: Int) {
            StepPrefs.setStepGoal(this@MainActivity, goal)
            StepWidgetProvider.refreshAll(this@MainActivity)
            if (StepPrefs.isNotifEnabled(this@MainActivity)) {
                runOnUiThread { startStepServiceInternal() }
            }
        }

        @JavascriptInterface
        fun isStepNotifEnabled(): Boolean = StepPrefs.isNotifEnabled(this@MainActivity)

        @JavascriptInterface
        fun setStepNotifEnabled(enabled: Boolean) {
            runOnUiThread {
                if (enabled) requestStepPermissionsAndStart() else stopStepServiceInternal()
            }
        }

        @JavascriptInterface
        fun addTestSteps(delta: Int): Int {
            val updated = StepPrefs.addSteps(this@MainActivity, delta)
            StepWidgetProvider.refreshAll(this@MainActivity)
            if (StepPrefs.isNotifEnabled(this@MainActivity)) {
                runOnUiThread { startStepServiceInternal() }
            }
            pushStepsToWeb(updated)
            return updated
        }

        @JavascriptInterface
        fun scheduleReminder(habitId: String, title: String, timeHHmm: String) {
            ReminderReceiver.scheduleDaily(this@MainActivity, habitId, title, timeHHmm)
        }

        @JavascriptInterface
        fun cancelReminder(habitId: String) {
            ReminderReceiver.cancel(this@MainActivity, habitId)
        }

        @JavascriptInterface
        fun isProUser(): Boolean = StepPrefs.isPro(this@MainActivity)

        @JavascriptInterface
        fun setProUser(enabled: Boolean) {
            StepPrefs.setPro(this@MainActivity, enabled)
        }

        @JavascriptInterface
        fun requestProPurchase(plan: String) {
            StepPrefs.setPro(this@MainActivity, true)
            runOnUiThread {
                val label = if (plan == "yearly") "年訂閱 NT$600（省 17%）" else "月訂閱 NT$60"
                Toast.makeText(this@MainActivity, "已啟用慢漫 Pro（測試模式：$label）", Toast.LENGTH_SHORT).show()
                webView.evaluateJavascript("window.onNativeProUpdated && window.onNativeProUpdated(true);", null)
            }
        }

        @JavascriptInterface
        fun syncHabitsForWidget(payloadJson: String) {
            HabitPrefs.syncFromWeb(this@MainActivity, payloadJson)
            HabitWidgetProvider.refreshAll(this@MainActivity)
        }

        @JavascriptInterface
        fun consumePendingWidgetLogs(): String {
            return HabitPrefs.consumePendingWidgetLogs(this@MainActivity)
        }

        @JavascriptInterface
        fun pickHabitPhoto(target: String) {
            pendingNativePhotoTarget = target.ifBlank { "new" }
            runOnUiThread {
                try {
                    nativePhotoPickerLauncher.launch(arrayOf("image/*"))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "無法開啟相簿選擇器", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun getSavedPhotosJson(): String {
            return HabitPrefs.getSavedPhotosJson(this@MainActivity)
        }

        @JavascriptInterface
        fun saveHabitPhoto(photoId: String, dataUrl: String): Boolean {
            val ok = HabitPrefs.savePhotoDataUrl(this@MainActivity, photoId, dataUrl)
            if (ok) HabitWidgetProvider.refreshAll(this@MainActivity)
            return ok
        }

        @JavascriptInterface
        fun deleteHabitPhoto(photoId: String) {
            HabitPrefs.deletePhoto(this@MainActivity, photoId)
            HabitWidgetProvider.refreshAll(this@MainActivity)
        }

        @JavascriptInterface
        fun printPdfReport() {
            runOnUiThread {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val adapter = webView.createPrintDocumentAdapter("慢漫_足跡報表")
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager.print("慢漫_足跡報表", adapter, attrs)
            }
        }
    }
}
