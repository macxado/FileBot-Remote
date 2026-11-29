package com.macxado.filebot.net

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * App settings. Everything is configured from the app itself (server, credentials, folders, presets, TMDB key).
 * The password is encrypted with AES-GCM using a key that lives in the Android Keystore.
 * Same file name and keys as the Java versions, so updating keeps the configuration.
 */
object Prefs {
    private const val FILE = "filebot_prefs"
    private const val KEY_ALIAS = "filebot_cred_key"
    private const val SCHEMA = 6
    const val BACKUP_APP = "FileBot Remote"
    /** Never exported: the password (encrypted with a key that only exists on this phone) and internal state. */
    private val NO_EXPORT = setOf("pass", "gmode", "schema")

    private lateinit var sp: SharedPreferences
    private var cachedPass: String? = null

    fun init(c: Context) {
        sp = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        migrate()
    }

    /** Schema upgrades: forces a new Groovy probe after updating. Installs older than schema 6 go through setup again. */
    private fun migrate() {
        val v = sp.getInt("schema", 0)
        if (v >= SCHEMA) return
        sp.edit().putInt("gmode", 0).putInt("schema", SCHEMA).apply()
    }

    // ---------------- server
    fun baseUrl(): String = sp.getString("baseUrl", "")!!.trim().trimEnd('/')
    fun user(): String = sp.getString("user", "")!!
    fun configured(): Boolean = sp.getBoolean("setupDone", false) && baseUrl().isNotEmpty()
    fun setSetupDone() = sp.edit().putBoolean("setupDone", true).apply()

    // ---------------- folders
    /** Media root: everything shown or changed stays inside it. */
    fun root(): String {
        var r = sp.getString("root", "/")!!.trim()
        if (r.isEmpty()) r = "/"
        while (r.length > 1 && r.endsWith("/")) r = r.dropLast(1)
        return r
    }

    /** Folder where the Folders tab opens (downloads). */
    fun startDir(): String {
        val s = sp.getString("startDir", "")!!.trim()
        val r = root()
        if (s.isEmpty() || !(s == r || s.startsWith(if (r == "/") "/" else "$r/"))) return r
        return s
    }

    fun inRoot(p: String?): Boolean {
        val r = root()
        if (p == null) return false
        return if (r == "/") p.startsWith("/") else p == r || p.startsWith("$r/")
    }

    // ---------------- search / engine
    fun tmdbKey(): String = sp.getString("tmdbKey", "")!!.trim()
    /** "builtin" (any FileBot Node) or "scripts" (own search/preview/apply.groovy). */
    fun engine(): String = sp.getString("engine", "builtin")!!
    fun scriptsDir(): String = sp.getString("scriptsDir", "/data/scripts")!!.trim().let { var d = it; while (d.length > 1 && d.endsWith("/")) d = d.dropLast(1); d }
    /** 0 = write the plan to tmpDir with Groovy, 1 = apply.groovy accepts plan=base64. */
    fun planMode(): Int = sp.getInt("planMode", 0)
    fun tmpDir(): String = sp.getString("tmpDir", "/tmp")!!
    /** How to run Groovy: 0 unknown, 1 inline g:, 2 fbm.groovy, -1 unavailable. */
    fun gmode(): Int = sp.getInt("gmode", 0)

    // ---------------- appearance / behaviour
    /** 0 = system, 1 = light, 2 = dark. */
    fun themeMode(): Int = sp.getInt("themeMode", 0)
    /** -1 = system color (Material You), 0..n = fixed seed. */
    fun seedIndex(): Int = sp.getInt("seedIndex", -1)
    fun amoled(): Boolean = sp.getBoolean("amoled", false)
    fun glass(): Boolean = sp.getBoolean("glass", true)
    fun fmShowAll(): Boolean = sp.getBoolean("fmShowAll", true)
    fun fmSort(): String = sp.getString("fmSort", "name")!!
    fun fmDesc(): Boolean = sp.getBoolean("fmDesc", false)
    fun cleanAfter(): Boolean = sp.getBoolean("cleanAfter", true)

    // ---------------- generic
    fun get(k: String, def: String?): String? = sp.getString(k, def)
    fun getInt(k: String, def: Int): Int = sp.getInt(k, def)
    fun getBool(k: String, def: Boolean): Boolean = sp.getBoolean(k, def)
    fun put(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun putInt(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    fun putBool(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    fun setConnection(url: String, user: String, pass: String?) {
        val e = sp.edit().putString("baseUrl", url.trim()).putString("user", user.trim()).putInt("gmode", 0)
        if (pass != null) {
            e.putString("pass", encrypt(pass))
            cachedPass = pass
        }
        e.apply()
    }

    fun hasPassword(): Boolean = sp.contains("pass")

    fun password(): String {
        cachedPass?.let { return it }
        val enc = sp.getString("pass", null) ?: return ""
        cachedPass = try { decrypt(enc) } catch (_: Exception) { "" }
        return cachedPass!!
    }

    // ---------------- backup
    fun exportJson(history: Boolean, version: String): JSONObject {
        val p = JSONObject()
        for ((k, v) in sp.all) {
            if (k in NO_EXPORT || (!history && k == "history") || v == null) continue
            val t = when (v) { is Int -> "i"; is Boolean -> "b"; is Long -> "l"; is Float -> "f"; is String -> "s"; else -> null } ?: continue
            p.put(k, JSONObject().put("t", t).put("v", v))
        }
        return JSONObject().put("app", BACKUP_APP).put("format", 1).put("version", version)
            .put("exported", System.currentTimeMillis()).put("prefs", p)
    }

    fun isBackup(o: JSONObject?): Boolean = o != null && BACKUP_APP == o.optString("app") && o.optJSONObject("prefs") != null

    /** Replaces the configuration with the backup. Keeps the password only if the server is the same. Returns true if a password must be typed. */
    fun importJson(o: JSONObject): Boolean {
        val p = o.optJSONObject("prefs") ?: return false
        val oldUrl = baseUrl()
        val pass = sp.getString("pass", null)
        val e = sp.edit().clear().putInt("schema", SCHEMA).putInt("gmode", 0)
        for (k in p.keys()) {
            if (k in NO_EXPORT) continue
            val item = p.optJSONObject(k) ?: continue
            when (item.optString("t")) {
                "s" -> e.putString(k, item.optString("v"))
                "i" -> e.putInt(k, item.optInt("v"))
                "b" -> e.putBoolean(k, item.optBoolean("v"))
                "l" -> e.putLong(k, item.optLong("v"))
                "f" -> e.putFloat(k, item.optDouble("v").toFloat())
            }
        }
        val newUrl = (p.optJSONObject("baseUrl")?.optString("v", "") ?: "").trim().trimEnd('/')
        val keepPass = pass != null && newUrl.isNotEmpty() && newUrl == oldUrl
        if (keepPass) e.putString("pass", pass) else cachedPass = null
        if (newUrl.isNotEmpty()) e.putBoolean("setupDone", true)
        e.commit()
        return !keepPass && newUrl.isNotEmpty()
    }

    /** Deletes all local configuration. */
    fun reset() {
        cachedPass = null
        sp.edit().clear().putInt("schema", SCHEMA).apply()
        try { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(KEY_ALIAS) } } catch (_: Exception) { }
    }

    // ---------------- encryption
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(KEY_ALIAS)) return (ks.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return kg.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = ByteArray(1 + iv.size + ct.size)
        out[0] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 1, iv.size)
        System.arraycopy(ct, 0, out, 1 + iv.size, ct.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(enc: String): String {
        val inp = Base64.decode(enc, Base64.NO_WRAP)
        val ivLen = inp[0].toInt()
        val iv = inp.copyOfRange(1, 1 + ivLen)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(c.doFinal(inp, 1 + ivLen, inp.size - 1 - ivLen), Charsets.UTF_8)
    }
}
