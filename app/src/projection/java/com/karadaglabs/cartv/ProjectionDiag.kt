package com.karadaglabs.cartv

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Gerçek araç denemesi için yapılandırılmış teşhis kaydı.
 *
 * Her olay tek satır:  EVT=<OLAY> k1=v1 k2=v2 ...
 *  - logcat etiketi: KaradagProjectionDiag
 *  - dosya: filesDir/projection-diag.log (en çok ~256 KB, döner)
 * Telefon uygulamasında menü -> "Araç teşhis kaydını paylaş" ile adb
 * gerekmeden paylaşılır.
 *
 * Olaylar: AA_PACKAGE, HOST_LOAD, SERVICE_CREATE/BIND/UNBIND/DESTROY,
 * ACTIVITY_CREATE/START/RESUME/PAUSE/STOP/DESTROY, WINDOW, DISPLAY,
 * SURFACE_CREATED/CHANGED/DESTROYED, PLAYER_SURFACE_BOUND/CLEARED,
 * VIDEO_FORMAT, PLAYBACK, PARK_GATE, CAR_DISCONNECTED, SESSION.
 *
 * ÖNEMLİ: DISPLAY satırındaki phoneDisplay=false, yüzeyin telefon
 * ekranında OLMADIĞINI gösterir; görüntünün fiziksel araç ekranına
 * ulaştığını tek başına KANITLAMAZ (araç ekranında gözle doğrulanmalı).
 */
object ProjectionDiag {

    const val TAG = "KaradagProjectionDiag"
    private const val FILE_NAME = "projection-diag.log"
    private const val MAX_BYTES = 256 * 1024L

    @Volatile
    private var file: File? = null
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    fun init(context: Context) {
        if (file != null) return
        file = File(context.applicationContext.filesDir, FILE_NAME)
        event(
            "SESSION",
            "app" to context.packageName,
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "android" to Build.VERSION.SDK_INT
        )
        logAndroidAuto(context)
    }

    fun logAndroidAuto(context: Context) {
        for (pkg in listOf("com.google.android.projection.gearhead", "com.google.android.projection.bumblebee")) {
            try {
                @Suppress("DEPRECATION")
                val info = context.packageManager.getPackageInfo(pkg, 0)
                val hasCode = (info.applicationInfo!!.flags and android.content.pm.ApplicationInfo.FLAG_HAS_CODE) != 0
                val installer = try {
                    if (Build.VERSION.SDK_INT >= 30) {
                        context.packageManager.getInstallSourceInfo(pkg).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getInstallerPackageName(pkg)
                    }
                } catch (_: Throwable) { null }
                @Suppress("DEPRECATION")
                event(
                    "AA_PACKAGE",
                    "pkg" to pkg,
                    "versionName" to info.versionName,
                    "versionCode" to (if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()),
                    "hasCode" to hasCode,
                    "stub" to (info.versionName?.contains("stub", true) == true),
                    "installer" to installer
                )
            } catch (_: Throwable) {
                event("AA_PACKAGE", "pkg" to pkg, "installed" to false)
            }
        }
        val selfInstaller = try {
            if (Build.VERSION.SDK_INT >= 30) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (_: Throwable) { null }
        // AA 17.x görünürlük denetimi kurulum kaynağına bakar (Fermata #846).
        event("SELF_INSTALL", "pkg" to context.packageName, "installer" to selfInstaller,
            "playInstalled" to (selfInstaller == "com.android.vending"))
    }

    fun event(name: String, vararg fields: Pair<String, Any?>) {
        val line = buildString {
            append("EVT=").append(name)
            for ((k, v) in fields) {
                append(' ').append(k).append('=')
                val s = v?.toString() ?: "null"
                if (s.any { it == ' ' || it == '=' }) append('"').append(s.replace("\"", "'")).append('"') else append(s)
            }
        }
        Log.i(TAG, line)
        write(line)
    }

    fun error(name: String, throwable: Throwable, vararg fields: Pair<String, Any?>) {
        val root = generateSequence(throwable) { it.cause }.last()
        event(name, *fields, "error" to "${root.javaClass.name}: ${root.message}")
    }

    @Synchronized
    private fun write(line: String) {
        val f = file ?: return
        try {
            if (f.length() > MAX_BYTES) {
                val old = File(f.parentFile, "$FILE_NAME.1")
                old.delete()
                f.renameTo(old)
            }
            f.appendText("${stamp.format(Date())} +${SystemClock.elapsedRealtime()}ms $line\n")
        } catch (_: Throwable) {
            // Teşhis yazımı uygulamayı asla bozmaz.
        }
    }

    /**
     * Paylaşılan metnin başındaki Türkçe özet: kurulum bilgileri ve son
     * araç bağlantısında Android Auto'nun hangi girişi açtığı.
     */
    fun summary(context: Context, log: String): String {
        val pm = context.packageManager
        fun version(pkg: String): String = try {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0).versionName ?: "?"
        } catch (_: Throwable) { "kurulu değil" }
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        } catch (_: Throwable) { null }
        val projection = android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory("com.google.android.gms.car.category.CATEGORY_PROJECTION")
            .setPackage(context.packageName)
        val projectionDeclared = try {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(projection, 0).isNotEmpty()
        } catch (_: Throwable) { false }

        return buildString {
            append("=== KaradagCarTV araç teşhis özeti ===\n")
            append("Uygulama: ").append(version(context.packageName))
                .append(" · yükleyici: ").append(installer ?: "bilinmiyor").append('\n')
            append("Android Auto: ").append(version("com.google.android.projection.gearhead")).append('\n')
            append("Telefon: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" · Android API ").append(Build.VERSION.SDK_INT).append('\n')
            append("ÖK TV servisi (CarVideoService) tanımlı: ").append(if (projectionDeclared) "evet" else "HAYIR").append('\n')
            for (line in summarize(log)) append(line).append('\n')
        }.trimEnd()
    }

    /** Kayıt metninden son araç bağlantısının sonucu (saf; birim testli). */
    fun summarize(log: String): List<String> {
        val lines = log.lineSequence().filter { "EVT=" in it }.toList()
        fun last(evt: String, contains: String? = null) = lines.lastOrNull {
            it.contains("EVT=$evt") && (contains == null || it.contains(contains))
        }
        fun at(line: String?) = line?.substringBefore(" +")?.take(19) ?: "yok"

        // Android Auto medya tarayıcısı Media3'e çoğu zaman kendi paketiyle
        // değil, genel uyumluluk denetleyicisi olarak bağlanır (gerçek araç
        // kaydı: pkg=android.media.session.MediaController).
        val aaMedia = lines.lastOrNull {
            it.contains("EVT=MEDIA_CONTROLLER") &&
                (it.contains("pkg=com.google.android.projection.gearhead") ||
                    it.contains("pkg=android.media.session.MediaController"))
        }
        val mirror = last("MIRROR_SESSION")
        val bind = last("SERVICE_BIND")
        val hostFail = last("HOST_LOAD", "ok=false")
        val hostOk = last("HOST_LOAD", "ok=true")
        val activity = last("ACTIVITY_CREATE")
        val video = lines.lastOrNull { it.contains("EVT=VIDEO_FORMAT") && !it.contains("size=0x0") }
        val gate = last("PARK_GATE")

        val out = mutableListOf(
            "Son Android Auto medya bağlantısı: ${at(aaMedia)}",
            "Son ÖK Yansıtma açılışı: ${at(mirror)}",
            "Son ÖK TV servis bağlantısı: ${at(bind)}",
            "Son ÖK TV ekranı (CarVideoActivity): ${at(activity)}",
            "Son video akışı: ${video?.substringAfter("EVT=VIDEO_FORMAT ")?.substringBefore(" item=") ?: "yok"}",
            "Son park kilidi kararı: ${gate?.substringAfter("EVT=PARK_GATE ")?.substringBefore(" sensors=") ?: "yok"}"
        )
        val verdict = when {
            bind == null && aaMedia == null && mirror == null ->
                "SONUÇ: Araç bağlantısı kaydı yok. Telefon araca bağlıyken uygulama araç ekranında hiç açılmamış."
            bind == null ->
                "SONUÇ: Android Auto uygulamayı tanıdı (medya/yansıtma) ama ÖK TV servisini hiç başlatmadı. " +
                    "Video girişi araçtaki uygulama listesinde görünmüyor ya da gizli."
            hostFail != null && (hostOk == null || lines.indexOf(hostFail) > lines.indexOf(hostOk)) ->
                "SONUÇ: ÖK TV başlatıldı ama Android Auto host kodu yüklenemedi: " +
                    hostFail.substringAfter("error=", "bilinmiyor")
            activity == null || lines.indexOf(activity) < lines.indexOf(bind) ->
                "SONUÇ: ÖK TV servisi bağlandı ama araç ekranı penceresi açılmadı."
            video == null ->
                "SONUÇ: ÖK TV araç ekranında açıldı; henüz video akışı başlamadı (kanal seçilmedi ya da yayın yüklenmedi)."
            else ->
                "SONUÇ: ÖK TV araç ekranında açıldı ve video akışı başladı."
        }
        out += verdict
        return out
    }

    /** Paylaşım için son kayıtlar (önceki dosya + güncel). */
    fun readAll(context: Context, maxChars: Int = 200_000): String {
        val dir = context.applicationContext.filesDir
        val text = listOf(File(dir, "$FILE_NAME.1"), File(dir, FILE_NAME))
            .filter { it.isFile }
            .joinToString("") { it.readText() }
        return if (text.length > maxChars) text.takeLast(maxChars) else text
    }
}
