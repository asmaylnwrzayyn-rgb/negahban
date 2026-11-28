package com.negahban.app

import android.content.Context
import java.security.MessageDigest

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("negahban", Context.MODE_PRIVATE)

    fun getWords(c: Context): String =
        sp(c).getString("words", null) ?: Words.DEFAULT.joinToString("\n")

    fun setWords(c: Context, words: String) {
        sp(c).edit().putString("words", words).putLong("ver", System.currentTimeMillis()).apply()
    }

    fun version(c: Context): Long = sp(c).getLong("ver", 0L)

    fun hasPin(c: Context): Boolean = sp(c).getString("pin", null) != null

    fun setPin(c: Context, pin: String) {
        sp(c).edit().putString("pin", hash(pin)).apply()
    }

    fun checkPin(c: Context, pin: String): Boolean = sp(c).getString("pin", null) == hash(pin)

    fun setUnlockUntil(c: Context, time: Long) {
        sp(c).edit().putLong("unlock", time).apply()
    }

    fun isUnlocked(c: Context): Boolean =
        !hasPin(c) || System.currentTimeMillis() < sp(c).getLong("unlock", 0L)

    private fun hash(pin: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(("negahban:$pin").toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
