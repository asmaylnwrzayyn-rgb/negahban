package com.negahban.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class BlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(pad, pad, pad, pad)
        root.setBackgroundColor(Color.parseColor("#1E2A38"))

        val icon = TextView(this)
        icon.text = "⛔"
        icon.textSize = 72f
        icon.gravity = Gravity.CENTER
        root.addView(icon)

        val title = TextView(this)
        title.text = "این محتوا مسدود شد"
        title.textSize = 26f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        root.addView(title)

        val sub = TextView(this)
        sub.text = "\nنگهبان از شما محافظت می‌کند 🛡️\n"
        sub.textSize = 16f
        sub.setTextColor(Color.parseColor("#B0BEC5"))
        sub.gravity = Gravity.CENTER
        root.addView(sub)

        val btn = Button(this)
        btn.text = "برگشت به صفحه اصلی"
        btn.setOnClickListener { goHome() }
        root.addView(btn)

        setContentView(root)
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN)
        home.addCategory(Intent.CATEGORY_HOME)
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(home)
        finish()
    }
}
