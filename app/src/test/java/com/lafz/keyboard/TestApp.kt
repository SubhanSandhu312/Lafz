package com.lafz.keyboard

import com.lafz.keyboard.data.Crypto
import javax.crypto.spec.SecretKeySpec

/** The app with a plain key, because the JVM has no Android Keystore. */
class TestApp : LafzApp() {
    override fun onCreate() {
        Crypto.keyOverride = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        super.onCreate()
    }
}
