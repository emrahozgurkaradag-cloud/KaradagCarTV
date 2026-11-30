package com.karadaglabs.cartv

import android.app.Activity
import androidx.media3.exoplayer.ExoPlayer

/**
 * play (varsayılan, Google Play'e uygun) yapı türü.
 *
 * Android Auto medya kategorisi yalnızca ses içindir: CarMediaService
 * oynatıcısı araç ekranına görüntü vermez, video izi kapalıdır.
 * Park hâlinde video, Google'ın "video" uygulama kategorisi
 * (android:appCategory="video") üzerinden PlayerActivity ile sunulur;
 * bkz. docs/ANDROID_AUTO.md.
 */
object CarPlayerBridge {

    /** Araç ekranına özel (resmî olmayan) video yüzeyi yok. */
    const val projectsVideo: Boolean = false

    fun attach(player: ExoPlayer) = Unit

    fun detach() = Unit

    /** play: araç sensör izni gerekmez. */
    fun requestCarPermissions(activity: Activity) = Unit

    /** play: projection teşhis kaydı yok. */
    val hasCarDiagnostics: Boolean = false

    fun carDiagnosticsText(context: android.content.Context): String = ""

    /** play: teşhis olayı kaydedilmez. */
    fun noteCarEvent(context: android.content.Context, name: String, vararg fields: Pair<String, Any?>) = Unit
}
