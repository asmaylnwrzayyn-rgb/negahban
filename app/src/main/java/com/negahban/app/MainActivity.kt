package com.negahban.app

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var enableBtn: Button
    private lateinit var adminBtn: Button
    private lateinit var pinHint: TextView
    private lateinit var pinInput: EditText
    private lateinit var pinBtn: Button
    private lateinit var editorBox: LinearLayout
    private lateinit var wordsInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(16)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(pad, pad, pad, pad)

        root.addView(label("🛡️ نگهبان", 28f, Gravity.CENTER))

        status = label("", 20f, Gravity.CENTER)
        status.setPadding(0, dp(12), 0, dp(12))
        root.addView(status)

        enableBtn = Button(this)
        enableBtn.text = "روشن کردن نگهبان"
        enableBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            toast("در لیست، «نگهبان» را پیدا و روشن کنید")
        }
        root.addView(enableBtn)

        adminBtn = Button(this)
        adminBtn.text = "فعال کردن ضدحذف"
        adminBtn.setOnClickListener {
            val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "با فعال کردن این، نگهبان از گوشی حذف نمی‌شود.")
            startActivity(i)
        }
        root.addView(adminBtn)

        root.addView(label("\n🔒 رمز", 20f, Gravity.START))
        pinHint = label("", 15f, Gravity.START)
        root.addView(pinHint)

        pinInput = EditText(this)
        pinInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        pinInput.hint = "رمز (حداقل ۴ رقم)"
        root.addView(pinInput)

        pinBtn = Button(this)
        pinBtn.setOnClickListener { onPinClick() }
        root.addView(pinBtn)

        editorBox = LinearLayout(this)
        editorBox.orientation = LinearLayout.VERTICAL
        editorBox.addView(label("\n📝 کلمه‌ها و سایت‌های ممنوع (هر خط یکی):", 16f, Gravity.START))

        wordsInput = EditText(this)
        wordsInput.minLines = 8
        wordsInput.gravity = Gravity.TOP or Gravity.START
        wordsInput.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        editorBox.addView(wordsInput)

        val saveBtn = Button(this)
        saveBtn.text = "ذخیره لیست"
        saveBtn.setOnClickListener {
            Prefs.setWords(this, wordsInput.text.toString())
            toast("ذخیره شد")
        }
        editorBox.addView(saveBtn)

        val lockBtn = Button(this)
        lockBtn.text = "قفل کردن دوباره"
        lockBtn.setOnClickListener {
            Prefs.setUnlockUntil(this, 0L)
            refresh()
        }
        editorBox.addView(lockBtn)

        root.addView(editorBox)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val on = isServiceOn()
        val alive = SystemClock.uptimeMillis() - WatchService.heartbeat < 30000
        status.text = when {
            on && alive -> "✅ نگهبان روشن است"
            on -> "⚠️ نگهبان از کار افتاده؛ یک بار خاموش و روشنش کنید"
            else -> "❌ نگهبان خاموش است"
        }
        enableBtn.visibility = if (on && alive) View.GONE else View.VISIBLE
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
        adminBtn.visibility = if (admin) View.GONE else View.VISIBLE
        status.text = status.text.toString() + if (admin) "\n✅ ضدحذف فعال است" else "\n❌ ضدحذف خاموش است"
        val fix = WatchService.canFix(this)
        status.text = status.text.toString() + if (fix) "\n✅ روشن شدن خودکار فعال است" else "\n❌ روشن شدن خودکار خاموش است"
        WatchService.start(this)

        val hasPin = Prefs.hasPin(this)
        val unlocked = Prefs.isUnlocked(this)
        when {
            !hasPin -> {
                pinHint.text = "اول یک رمز بگذارید تا کسی نتواند نگهبان را خاموش یا پاک کند."
                pinBtn.text = "ذخیره رمز"
            }
            unlocked -> {
                pinHint.text = "قفل باز است (۵ دقیقه). الان می‌توانید لیست را عوض کنید، رمز جدید بگذارید، یا نگهبان را از تنظیمات خاموش کنید."
                pinBtn.text = "ذخیره رمز جدید"
            }
            else -> {
                pinHint.text = "برای تغییر لیست یا خاموش کردن نگهبان، رمز را وارد کنید."
                pinBtn.text = "باز کردن قفل"
            }
        }

        editorBox.visibility = if (unlocked) View.VISIBLE else View.GONE
        if (unlocked && wordsInput.text.isEmpty()) wordsInput.setText(Prefs.getWords(this))
    }

    private fun onPinClick() {
        val pin = pinInput.text.toString().trim()
        if (pin.length < 4) {
            toast("رمز باید حداقل ۴ رقم باشد")
            return
        }
        if (!Prefs.hasPin(this) || Prefs.isUnlocked(this)) {
            Prefs.setPin(this, pin)
            Prefs.setUnlockUntil(this, 0L)
            toast("رمز ذخیره شد. آن را فراموش نکنید!")
        } else if (Prefs.checkPin(this, pin)) {
            Prefs.setUnlockUntil(this, System.currentTimeMillis() + 5 * 60 * 1000L)
            toast("قفل برای ۵ دقیقه باز شد")
        } else {
            toast("رمز اشتباه است")
        }
        pinInput.setText("")
        refresh()
    }

    private fun isServiceOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return s.contains("$packageName/")
    }

    private fun label(t: String, size: Float, g: Int): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = size
        v.gravity = g
        return v
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
