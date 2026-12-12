package ir.saas.androidbot

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {

    // ==================== مدل داده ====================
    data class Applicant(
        val id: String = "",
        val name: String = "",
        val surname: String = "",
        val fathersName: String = "",
        val grandfathersName: String = "",
        val mothersName: String = "",
        val dateOfBirth: String = "",          // yyyy/mm/dd
        val gender: String = "",
        val occupation: String = "",
        val religion: String = "",
        val country: String = "",
        val province: String = "",
        val city: String = "",
        val durationOfResidenceAbroad: String = "",
        val maritalStatus: String = "",
        val motherTongue: String = "",
        val phoneNumber: String = "",
        val postAddress: String = "",
        val team: String = "",                 // انتخاب محل (مثل مشهد)
        val foreignDocumentNumber: String = "",
        val documentTazkira: String = ""       // نوعیت اسناد خارجی
    )

    data class Extension(val name: String, val code: String, var enabled: Boolean = false)

    // ==================== متغیرها ====================
    private lateinit var root: LinearLayout
    private lateinit var web: WebView
    private val prefs by lazy { getSharedPreferences("androidbot", MODE_PRIVATE) }

    private val applicants = mutableListOf<Applicant>()
    private val extensions = mutableListOf<Extension>()

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var logFolderUri: Uri? = null

    private val REQUEST_EXCEL = 5001
    private val REQUEST_LOG_FOLDER = 5002
    private val REQUEST_EXTENSION = 4102
    private val REQUEST_UPLOAD = 4103

    private val defaultUrl = "https://ivsf.gsia.gov.af/appointment_form"

    // ==================== شروع ====================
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

    // ==================== ذخیره‌سازی ساده ====================
    private fun loadData() {
        try {
            val a = JSONArray(prefs.getString("extensions", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                extensions.add(Extension(o.optString("name"), o.optString("code"), o.optBoolean("enabled", false)))
            }
        } catch (_: Exception) {}

        val folder = prefs.getString("log_folder", null)
        if (folder != null) logFolderUri = Uri.parse(folder)
    }

    private fun saveData() {
        val e = JSONArray()
        extensions.forEach {
            e.put(JSONObject().put("name", it.name).put("code", it.code).put("enabled", it.enabled))
        }
        prefs.edit()
            .putString("extensions", e.toString())
            .putString("log_folder", logFolderUri?.toString())
            .apply()
    }

    // ==================== UI Helpers ====================
    private fun base(title: String) {
        root.removeAllViews()
        root.addView(TextView(this).apply {
            text = title
            textSize = 22f
            setTextColor(0xff0f172a.toInt())
            setPadding(0, 0, 0, 12)
        })
    }

    private fun info(text: String) {
        root.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(0xff475569.toInt())
            setPadding(0, 6, 0, 10)
        })
    }

    private fun btn(label: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = label
            setOnClickListener { action() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    // ==================== صفحه اصلی ====================
    private fun home() {
        base("ربات همراه · نسخه 0.4.0")
        info("Android ${Build.VERSION.RELEASE} · اطلاعات در فضای خصوصی دستگاه ذخیره می‌شود.")

        btn("۱. انتخاب فایل اکسل (.xlsx)") { pickExcel() }
        btn("۲. انتخاب پوشه ذخیره لاگ‌ها") { pickLogFolder() }
        btn("۳. مدیریت متقاضیان (${applicants.size})") { applicantPage() }
        btn("۴. مرورگر داخلی و پرکردن فرم") { browserPage(defaultUrl) }
        btn("۵. مدیریت افزونه‌ها (${extensions.count { it.enabled }} فعال)") { extensionPage() }
        btn("راهنما") { helpPage() }

        if (logFolderUri != null) {
            info("پوشه لاگ انتخاب شده است.")
        } else {
            info("هنوز پوشه لاگ انتخاب نشده.")
        }
    }

    // ==================== انتخاب اکسل ====================
    private fun pickExcel() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }
        startActivityForResult(intent, REQUEST_EXCEL)
    }

    private fun readExcel(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                val workbook = WorkbookFactory.create(input)
                val sheet = workbook.getSheetAt(0)
                val formatter = DataFormatter()

                applicants.clear()

                // ردیف ۰ = هدر
                for (rowIndex in 1..sheet.lastRowNum) {
                    val row = sheet.getRow(rowIndex) ?: continue

                    fun cell(col: Int): String {
                        val c = row.getCell(col) ?: return ""
                        return formatter.formatCellValue(c).trim()
                    }

                    // ترتیب ستون‌ها بر اساس تصویری که فرستادی (از چپ به راست در اکسل معمولاً)
                    // اگر ترتیب ستون‌ها فرق داشت بگو تا اصلاح کنم
                    val id = cell(0)
                    val name = cell(1)
                    val surname = cell(2)
                    val fathersName = cell(3)
                    val grandfathersName = cell(4)
                    val mothersName = cell(5)
                    val dobRaw = cell(6)
                    val gender = cell(7)
                    val occupation = cell(8)
                    val religion = cell(9)
                    val country = cell(10)
                    val province = cell(11)
                    val city = cell(12)
                    val duration = cell(13)
                    val marital = cell(14)
                    val motherTongue = cell(15)
                    val postAddress = cell(16)
                    val phone = cell(17)
                    val team = cell(18)               // انتخاب محل
                    val foreignDocNum = cell(19)
                    val docType = cell(20)            // نوعیت اسناد خارجی

                    if (name.isBlank() && surname.isBlank()) continue

                    val dob = convertDate(dobRaw)

                    applicants.add(
                        Applicant(
                            id = id,
                            name = name,
                            surname = surname,
                            fathersName = fathersName,
                            grandfathersName = grandfathersName,
                            mothersName = mothersName,
                            dateOfBirth = dob,
                            gender = gender,
                            occupation = occupation,
                            religion = religion,
                            country = country,
                            province = province,
                            city = city,
                            durationOfResidenceAbroad = duration,
                            maritalStatus = marital,
                            motherTongue = motherTongue,
                            phoneNumber = phone,
                            postAddress = postAddress,
                            team = team,
                            foreignDocumentNumber = foreignDocNum,
                            documentTazkira = docType
                        )
                    )
                }
                workbook.close()
            }

            Toast.makeText(this, "${applicants.size} متقاضی خوانده شد", Toast.LENGTH_LONG).show()
            applicantPage()
        } catch (e: Exception) {
            Toast.makeText(this, "خطا در خواندن اکسل: ${e.message}", Toast.LENGTH_LONG).show()
            e.printStackTrace()
        }
    }

    private fun convertDate(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            // ورودی: dd/mm/yyyy یا d/m/yyyy
            val parts = raw.replace("-", "/").split("/")
            if (parts.size == 3) {
                val d = parts[0].padStart(2, '0')
                val m = parts[1].padStart(2, '0')
                val y = parts[2]
                "$y/$m/$d"
            } else raw
        } catch (_: Exception) {
            raw
        }
    }

    // ==================== انتخاب پوشه لاگ ====================
    private fun pickLogFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        startActivityForResult(intent, REQUEST_LOG_FOLDER)
    }

    private fun writeLog(applicant: Applicant, status: String, extra: String = "") {
        val folder = logFolderUri ?: run {
            Toast.makeText(this, "ابتدا پوشه لاگ را انتخاب کنید", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val treeId = DocumentsContract.getTreeDocumentId(folder)
            val logDirUri = DocumentsContract.buildDocumentUriUsingTree(
                folder,
                "$treeId/log"
            )

            // ساخت پوشه log اگر وجود نداشته باشد
            try {
                DocumentsContract.createDocument(
                    contentResolver,
                    folder,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    "log"
                )
            } catch (_: Exception) {}

            val fileName = "${applicant.id.ifBlank { "no-id" }}_${applicant.name}_${System.currentTimeMillis()}.txt"
            val fileUri = DocumentsContract.createDocument(
                contentResolver,
                logDirUri,
                "text/plain",
                fileName
            ) ?: return

            contentResolver.openOutputStream(fileUri)?.use { os ->
                BufferedWriter(OutputStreamWriter(os, Charsets.UTF_8)).use { writer ->
                    writer.write("===== لاگ متقاضی =====\n")
                    writer.write("زمان: ${SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.US).format(Date())}\n")
                    writer.write("وضعیت: $status\n")
                    writer.write("ID: ${applicant.id}\n")
                    writer.write("نام: ${applicant.name} ${applicant.surname}\n")
                    writer.write("نام پدر: ${applicant.fathersName}\n")
                    writer.write("تاریخ تولد: ${applicant.dateOfBirth}\n")
                    writer.write("موبایل: ${applicant.phoneNumber}\n")
                    writer.write("محل: ${applicant.team}\n")
                    writer.write("شماره سند: ${applicant.foreignDocumentNumber}\n")
                    writer.write("نوع سند: ${applicant.documentTazkira}\n")
                    if (extra.isNotBlank()) writer.write("\nجزئیات:\n$extra\n")
                    writer.write("========================\n")
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "خطا در ذخیره لاگ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ==================== صفحه متقاضیان ====================
    private fun applicantPage() {
        base("متقاضیان (${applicants.size})")

        if (applicants.isEmpty()) {
            info("هنوز فایلی خوانده نشده یا لیست خالی است.")
        } else {
            info("برای پرکردن فرم، ابتدا مرورگر را باز کنید و بعد از اینجا انتخاب کنید.")
        }

        applicants.forEachIndexed { index, a ->
            btn("${a.id} | ${a.name} ${a.surname} | ${a.phoneNumber}") {
                applicantActions(index)
            }
        }

        btn("انتخاب بازه و پرکردن گروهی") { rangeFillDialog() }
        btn("بازگشت") { home() }
    }

    private fun applicantActions(index: Int) {
        val a = applicants[index]
        AlertDialog.Builder(this)
            .setTitle("${a.name} ${a.surname}")
            .setItems(arrayOf("پرکردن این متقاضی", "مشاهده جزئیات", "حذف")) { _, which ->
                when (which) {
                    0 -> fillOne(a)
                    1 -> showDetails(a)
                    2 -> {
                        applicants.removeAt(index)
                        applicantPage()
                    }
                }
            }.show()
    }

    private fun showDetails(a: Applicant) {
        val msg = """
            ID: ${a.id}
            نام: ${a.name}
            تخلص: ${a.surname}
            نام پدر: ${a.fathersName}
            نام پدربزرگ: ${a.grandfathersName}
            نام مادر: ${a.mothersName}
            تاریخ تولد: ${a.dateOfBirth}
            جنسیت: ${a.gender}
            شغل: ${a.occupation}
            دین: ${a.religion}
            کشور: ${a.country}
            ولایت: ${a.province}
            شهر: ${a.city}
            مدت اقامت: ${a.durationOfResidenceAbroad}
            وضعیت تأهل: ${a.maritalStatus}
            زبان مادری: ${a.motherTongue}
            موبایل: ${a.phoneNumber}
            آدرس: ${a.postAddress}
            محل: ${a.team}
            شماره سند: ${a.foreignDocumentNumber}
            نوع سند: ${a.documentTazkira}
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("جزئیات")
            .setMessage(msg)
            .setPositiveButton("بستن", null)
            .show()
    }

    private fun rangeFillDialog() {
        if (applicants.isEmpty()) {
            Toast.makeText(this, "لیست خالی است", Toast.LENGTH_SHORT).show()
            return
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }

        val from = EditText(this).apply {
            hint = "از ردیف (مثلاً 1)"
            setText("1")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val to = EditText(this).apply {
            hint = "تا ردیف (مثلاً 10)"
            setText(applicants.size.toString())
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }

        box.addView(from)
        box.addView(to)

        AlertDialog.Builder(this)
            .setTitle("انتخاب بازه")
            .setView(box)
            .setPositiveButton("شروع پرکردن") { _, _ ->
                val start = from.text.toString().toIntOrNull()?.coerceIn(1, applicants.size) ?: 1
                val end = to.text.toString().toIntOrNull()?.coerceIn(1, applicants.size) ?: applicants.size
                if (start > end) {
                    Toast.makeText(this, "بازه نامعتبر است", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                // پرکردن یکی‌یکی
                for (i in (start - 1) until end) {
                    fillOne(applicants[i])
                }
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    // ==================== پرکردن فرم ====================
    private fun fillOne(a: Applicant) {
        if (!::web.isInitialized) {
            Toast.makeText(this, "ابتدا مرورگر داخلی را باز کنید", Toast.LENGTH_LONG).show()
            return
        }

        val js = buildFillScript(a)
        web.evaluateJavascript(js) { result ->
            writeLog(a, "پرکردن انجام شد", result ?: "")
            Toast.makeText(this, "فرم برای ${a.name} پر شد", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildFillScript(a: Applicant): String {
        // تبدیل مقادیر برای جلوگیری از مشکل کوتیشن
        fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ")

        return """
            (function() {
                function set(name, value) {
                    if (!value) return;
                    var el = document.querySelector('[name="' + name + '"]') || 
                             document.getElementById(name) ||
                             document.querySelector('input[placeholder*="' + name + '"]');
                    if (el) {
                        el.value = value;
                        el.dispatchEvent(new Event('input', { bubbles: true }));
                        el.dispatchEvent(new Event('change', { bubbles: true }));
                    }
                }

                set('name', '${esc(a.name)}');
                set('surname', '${esc(a.surname)}');
                set('fathers_name', '${esc(a.fathersName)}');
                set('grandfathers_name', '${esc(a.grandfathersName)}');
                set('mothers_name', '${esc(a.mothersName)}');
                set('date_of_birth', '${esc(a.dateOfBirth)}');
                set('gender', '${esc(a.gender)}');
                set('occupation', '${esc(a.occupation)}');
                set('religion', '${esc(a.religion)}');
                set('country', '${esc(a.country)}');
                set('province', '${esc(a.province)}');
                set('city', '${esc(a.city)}');
                set('duration_of_residence_abroad', '${esc(a.durationOfResidenceAbroad)}');
                set('marital_status', '${esc(a.maritalStatus)}');
                set('mother_tongue', '${esc(a.motherTongue)}');
                set('phone_number', '${esc(a.phoneNumber)}');
                set('post_address', '${esc(a.postAddress)}');
                set('team', '${esc(a.team)}');
                set('foreign_document_number', '${esc(a.foreignDocumentNumber)}');
                set('document_tazkira', '${esc(a.documentTazkira)}');

                return 'OK';
            })();
        """.trimIndent()
    }

    // ==================== مرورگر ====================
    private fun browserPage(url: String) {
        base("مرورگر داخلی")

        val address = EditText(this).apply {
            hint = "آدرس سایت"
            setSingleLine(true)
            setText(url)
        }
        root.addView(address)

        btn("باز کردن آدرس") { loadAddress(address.text.toString()) }
        info("بعد از باز شدن صفحه، از بخش متقاضیان دکمه پرکردن را بزن.")

        web = WebView(this).apply {
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    injectExtensions()
                }
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = false
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = callback
                    val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                    return try {
                        startActivityForResult(intent, REQUEST_UPLOAD)
                        true
                    } catch (_: Exception) {
                        fileCallback = null
                        false
                    }
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        btn("بازگشت به خانه") {
            web.stopLoading()
            home()
        }
        loadAddress(url)
    }

    private fun loadAddress(raw: String) {
        val value = raw.trim()
        if (!value.startsWith("http")) {
            Toast.makeText(this, "آدرس باید با http شروع شود", Toast.LENGTH_SHORT).show()
            return
        }
        if (::web.isInitialized) web.loadUrl(value)
    }

    private fun injectExtensions() {
        if (!::web.isInitialized) return
        if (web.url?.contains("ivsf.gsia.gov.af", true) != true) return
        extensions.filter { it.enabled }.forEach { ext ->
            val wrapped = "(function(){try{\n${ext.code}\n}catch(e){console.error(e)}})();"
            web.evaluateJavascript(wrapped, null)
        }
    }

    // ==================== افزونه‌ها ====================
    private fun extensionPage() {
        base("مدیریت افزونه‌ها")
        info("فقط فایل‌های .js ساده که با DOM کار می‌کنند پشتیبانی می‌شوند.")

        btn("＋ افزودن افزونه") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "text/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQUEST_EXTENSION)
        }

        extensions.forEachIndexed { i, ext ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val check = CheckBox(this).apply {
                text = ext.name
                isChecked = ext.enabled
                setOnCheckedChangeListener { _, checked ->
                    ext.enabled = checked
                    saveData()
                    if (::web.isInitialized) injectExtensions()
                }
            }
            row.addView(check, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "حذف"
                setOnClickListener {
                    extensions.removeAt(i)
                    saveData()
                    extensionPage()
                }
            })
            root.addView(row)
        }
        btn("بازگشت") { home() }
    }

    // ==================== راهنما ====================
    private fun helpPage() {
        base("راهنما")
        info("""
            • فایل اکسل باید .xlsx باشد.
            • ردیف اول هدر است.
            • تاریخ‌ها از dd/mm/yyyy به yyyy/mm/dd تبدیل می‌شوند.
            • لاگ هر نفر داخل پوشه log ذخیره می‌شود.
            • کپچا و ثبت نهایی را خودت انجام بده.
            • افزونه‌های Chrome کامل پشتیبانی نمی‌شوند.
        """.trimIndent())
        btn("بازگشت") { home() }
    }

    // ==================== نتایج Activity ====================
    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode != RESULT_OK || data == null) return

        when (requestCode) {
            REQUEST_EXCEL -> {
                data.data?.let { uri ->
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    readExcel(uri)
                }
            }
            REQUEST_LOG_FOLDER -> {
                data.data?.let { uri ->
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                    logFolderUri = uri
                    saveData()
                    Toast.makeText(this, "پوشه لاگ ذخیره شد", Toast.LENGTH_SHORT).show()
                    home()
                }
            }
            REQUEST_UPLOAD -> {
                val result = if (data.data != null) arrayOf(data.data!!) else null
                fileCallback?.onReceiveValue(result)
                fileCallback = null
            }
            REQUEST_EXTENSION -> {
                val uri = data.data ?: return
                try {
                    val code = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    if (code.isBlank()) throw Exception("فایل خالی است")
                    val name = uri.lastPathSegment?.substringAfterLast(':') ?: "ext-${extensions.size + 1}.js"
                    extensions.add(Extension(name, code, true))
                    saveData()
                    extensionPage()
                    Toast.makeText(this, "افزونه اضافه شد", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "خطا: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else home()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.destroy()
        }
        super.onDestroy()
    }
}
