package ir.saas.androidbot

import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<TextView>(R.id.deviceText).text = deviceSummary()
        findViewById<Button>(R.id.applicantsButton).setOnClickListener { notReady("مدیریت اطلاعات") }
        findViewById<Button>(R.id.tasksButton).setOnClickListener { notReady("عملیات و فرم‌ها") }
        findViewById<Button>(R.id.scheduleButton).setOnClickListener { notReady("زمان‌بندی") }
        findViewById<Button>(R.id.settingsButton).setOnClickListener { notReady("تنظیمات") }
    }

    private fun deviceSummary(): String {
        val memory = (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager)
            .let { manager -> android.app.ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem }
        val ramGb = memory / (1024.0 * 1024.0 * 1024.0)
        return "اندروید ${Build.VERSION.RELEASE} · حدود ${"%.1f".format(ramGb)} گیگابایت RAM"
    }

    private fun notReady(section: String) {
        Toast.makeText(this, "$section در مرحله بعد فعال می‌شود", Toast.LENGTH_SHORT).show()
    }
}
