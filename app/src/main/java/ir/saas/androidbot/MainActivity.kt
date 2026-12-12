package ir.saas.androidbot

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private data class Applicant(val name: String, val mobile: String, val note: String)
    private data class Extension(val name: String, val code: String, var enabled: Boolean = false)

    private lateinit var root: LinearLayout
    private lateinit var web: WebView
    private val prefs by lazy { getSharedPreferences("androidbot", MODE_PRIVATE) }
    private val applicants = mutableListOf<Applicant>()
    private val extensions = mutableListOf<Extension>()
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val pickExtension = 4102
    private val pickUpload = 4103
    private val defaultUrl = "https://ivsf.gsia.gov.af/appointment_form"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadData()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 18)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xfff1f5f9.toInt())
        }
        setContentView(root)
        home()
    }

    private fun loadData() {
        try {
            val a = JSONArray(prefs.getString("applicants", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                applicants.add(Applicant(o.optString("name"), o.optString("mobile"), o.optString("note")))
            }
        } catch (_: Exception) { }
        try {
            val a = JSONArray(prefs.getString("extensions", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                extensions.add(Extension(o.optString("name"), o.optString("code"), o.optBoolean("enabled", false)))
            }
        } catch (_: Exception) { }
    }

    private fun saveData() {
        val a = JSONArray()
        applicants.forEach { a.put(JSONObject().put("name", it.name).put("mobile", it.mobile).put("note", it.note)) }
        val e = JSONArray()
        extensions.forEach { e.put(JSONObject().put("name", it.name).put("code", it.code).put("enabled", it.enabled)) }
        prefs.edit().putString("applicants", a.toString()).putString("extensions", e.toString()).apply()
    }

    private fun base(title: String) {
        root.removeAllViews()
        root.addView(TextView(this).apply {
            text = title; textSize = 23f; setTextColor(0xff0f172a.toInt()); setPadding(0, 0, 0, 14)
        })
    }

    private fun info(text: String) {
        root.addView(TextView(this).apply {
            this.text = text; textSize = 14f; setTextColor(0xff475569.toInt()); setPadding(0, 8, 0, 12)
        })
    }

    private fun btn(label: String, action: () -> Unit) {
        root.addView(Button(this).apply { text = label; setOnClickListener { action() } },
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun home() {
        base("ربات همراه · نسخه 0.3.0")
        info("مدیریت اطلاعات و افزونه‌ها روی گوشی · Android ${Build.VERSION.RELEASE}\nاطلاعات برنامه در فضای خصوصی همین دستگاه ذخیره می‌شود.")
        btn("مدیریت متقاضیان (${applicants.size})") { applicantPage() }
        btn("مرورگر داخلی و فرم سایت") { browserPage(defaultUrl) }
        btn("مدیریت افزونه‌ها (${extensions.count { it.enabled }} فعال از ${extensions.size})") { extensionPage() }
        btn("راهنما و وضعیت انتقال") { helpPage() }
        info("هسته کامل Node.js و زمان‌بند نسخه ویندوزی هنوز به اندروید منتقل نشده‌اند. افزونه‌های JavaScript سازگار را می‌توانی وارد و روشن/خاموش کنی.")
    }

    private fun applicantPage() {
        base("مدیریت متقاضیان")
        btn("افزودن متقاضی") { editApplicant(null) }
        if (applicants.isEmpty()) info("هنوز متقاضی‌ای ذخیره نشده است.")
        applicants.forEachIndexed { index, a ->
            btn("${a.name.ifBlank { "بدون نام" }} · ${a.mobile}") { applicantActions(index) }
        }
        btn("بازگشت") { home() }
    }

    private fun applicantActions(index: Int) {
        AlertDialog.Builder(this).setTitle("عملیات متقاضی")
            .setItems(arrayOf("ویرایش", "حذف")) { _, which ->
                if (which == 0) editApplicant(index) else {
                    applicants.removeAt(index); saveData(); applicantPage()
                }
            }.show()
    }

    private fun editApplicant(index: Int?) {
        val old = index?.let { applicants[it] }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 8, 28, 8) }
        fun field(hint: String, value: String): EditText {
            val e = EditText(this).apply { this.hint = hint; setText(value) }
            box.addView(e); return e
        }
        val name = field("نام و نام خانوادگی *", old?.name ?: "")
        val mobile = field("شماره همراه", old?.mobile ?: "")
        val note = field("یادداشت", old?.note ?: "")
        AlertDialog.Builder(this).setTitle("اطلاعات متقاضی").setView(box)
            .setPositiveButton("ذخیره") { _, _ ->
                if (name.text.toString().isBlank()) {
                    Toast.makeText(this, "نام الزامی است", Toast.LENGTH_SHORT).show()
                } else {
                    val a = Applicant(name.text.toString().trim(), mobile.text.toString().trim(), note.text.toString().trim())
                    if (index == null) applicants.add(a) else applicants[index] = a
                    saveData(); applicantPage()
                }
            }.setNegativeButton("انصراف", null).show()
    }

    private fun extensionPage() {
        base("مدیریت افزونه‌ها")
        info("فایل‌های JavaScript با پسوند .js را وارد کن. وضعیت هر افزونه ذخیره می‌شود و فقط افزونه‌های فعال پس از بارگذاری صفحه در مرورگر داخلی اجرا می‌شوند. فقط کد مورداعتماد نصب کن.")
        btn("＋ افزودن افزونه JavaScript") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "text/*"; addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, pickExtension)
        }
        if (extensions.isEmpty()) info("هنوز افزونه‌ای اضافه نشده است.")
        extensions.forEachIndexed { i, ext ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            val check = CheckBox(this).apply {
                text = ext.name; isChecked = ext.enabled
                setOnCheckedChangeListener { _, checked ->
                    ext.enabled = checked; saveData()
                    if (::web.isInitialized) injectExtensions()
                }
            }
            row.addView(check, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "حذف"
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setMessage("افزونه حذف شود؟")
                        .setPositiveButton("حذف") { _, _ -> extensions.removeAt(i); saveData(); extensionPage() }
                        .setNegativeButton("انصراف", null).show()
                }
            })
            root.addView(row)
        }
        btn("بازگشت") { home() }
    }

    private fun browserPage(url: String) {
        base("مرورگر داخلی")
        val address = EditText(this).apply { hint = "آدرس سایت با https://"; setSingleLine(true); setText(url) }
        root.addView(address)
        btn("باز کردن آدرس") { loadAddress(address.text.toString()) }
        info("افزونه‌های روشن روی صفحه بارگذاری‌شده اجرا می‌شوند. کپچا را شخصاً حل کن و ثبت نهایی را خودت انجام بده.")
        web = WebView(this).apply {
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, pageUrl: String?) { injectExtensions() }
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(view: WebView?, callback: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = callback
                    val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                    return try { startActivityForResult(intent, pickUpload); true } catch (_: Exception) { fileCallback = null; false }
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        btn("بازگشت به خانه") { web.stopLoading(); home() }
        loadAddress(url)
    }

    private fun loadAddress(raw: String) {
        val value = raw.trim()
        if (!(value.startsWith("https://") || value.startsWith("http://"))) {
            Toast.makeText(this, "آدرس باید با http:// یا https:// شروع شود", Toast.LENGTH_SHORT).show(); return
        }
        if (::web.isInitialized) web.loadUrl(value)
    }

    private fun injectExtensions() {
        if (!::web.isInitialized) return
        if (web.url?.contains("ivsf.gsia.gov.af", ignoreCase = true) != true) return
        extensions.filter { it.enabled }.forEach { ext ->
            val wrapped = "(function(){try{\n" + ext.code + "\n}catch(e){console.error('AndroidBot extension error',e)}})();"
            web.evaluateJavascript(wrapped, null)
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickUpload) {
            val result = if (resultCode == RESULT_OK && data?.data != null) arrayOf(data.data!!) else null
            fileCallback?.onReceiveValue(result); fileCallback = null
            return
        }
        if (requestCode == pickExtension && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val code = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code.isBlank()) throw IllegalArgumentException("فایل خالی است")
                if (code.length > 500_000) throw IllegalArgumentException("حجم افزونه بیش از حد مجاز است")
                val name = uri.lastPathSegment?.substringAfterLast(':') ?: "extension-${extensions.size + 1}.js"
                extensions.add(Extension(name, code, true))
                saveData(); extensionPage()
                Toast.makeText(this, "افزونه اضافه و فعال شد", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خواندن افزونه ناموفق بود: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun helpPage() {
        base("راهنما و محدودیت‌ها")
        info("• داده‌های متقاضی و کد افزونه‌ها در فضای خصوصی برنامه ذخیره می‌شوند.\n\n• افزونه‌های Chrome با فرمت CRX و APIهای chrome.* مستقیماً در WebView اجرا نمی‌شوند؛ باید هر افزونه برای محیط اندروید بازنویسی شود.\n\n• این نسخه امکان افزودن فایل JavaScript، روشن/خاموش کردن و اجرای آن در مرورگر داخلی را دارد.\n\n• فایل‌های داده، پروفایل مرورگر و مدارک شخصی داخل بسته پروژه قرار داده نشده‌اند.\n\n• هسته Node.js، WebSocket، زمان‌بند و موتور Playwright نسخه ویندوزی هنوز منتقل نشده‌اند.\n\n• کپچا و تأیید ثبت نهایی به عهده کاربر است.")
        btn("بازگشت") { home() }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else home()
    }

    override fun onDestroy() {
        if (::web.isInitialized) { web.stopLoading(); web.destroy() }
        super.onDestroy()
    }
}
