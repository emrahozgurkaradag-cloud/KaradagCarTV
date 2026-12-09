package com.karadaglabs.cartv

import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectionDiagSummaryTest {

    private fun line(time: String, evt: String) = "2026-11-30 $time +1000ms EVT=$evt"

    private fun verdict(log: String) = ProjectionDiag.summarize(log).last()

    @Test
    fun noCarEventsMeansAppNeverOpenedInCar() {
        assertTrue(verdict("").contains("Araç bağlantısı kaydı yok"))
    }

    @Test
    fun mediaOnlyMeansVideoEntryHiddenByAndroidAuto() {
        val log = listOf(
            line("14:04:00.000", "MEDIA_SERVICE_CREATE"),
            line("14:04:01.000", "MEDIA_CONTROLLER pkg=com.google.android.projection.gearhead")
        ).joinToString("\n")
        val v = verdict(log)
        assertTrue(v, v.contains("ÖK TV servisini hiç başlatmadı"))
        assertTrue(ProjectionDiag.summarize(log).first().contains("2026-11-30 14:04:01"))
    }

    @Test
    fun realCarLogWithCompatControllerCountsAsAndroidAutoMedia() {
        // 09.12.2026 Peugeot kaydı: AA medya bölümü açıldı, ÖK TV hiç bağlanmadı.
        val log = listOf(
            line("14:04:29.347", "MEDIA_SERVICE_CREATE"),
            line("14:04:29.630", "MEDIA_CONTROLLER pkg=android.media.session.MediaController")
        ).joinToString("\n")
        val v = verdict(log)
        assertTrue(v, v.contains("ÖK TV servisini hiç başlatmadı"))
    }

    @Test
    fun hostLoadFailureIsReportedWithError() {
        val log = listOf(
            line("14:05:00.000", "SERVICE_BIND hostReady=false"),
            line("14:05:00.100", "HOST_LOAD ok=false error=\"java.lang.ClassNotFoundException: x\"")
        ).joinToString("\n")
        val v = verdict(log)
        assertTrue(v, v.contains("host kodu yüklenemedi") && v.contains("ClassNotFoundException"))
    }

    @Test
    fun openedWithoutStreamAndOpenedWithStream() {
        val opened = listOf(
            line("14:06:00.000", "HOST_LOAD ok=true"),
            line("14:06:00.100", "SERVICE_BIND hostReady=true"),
            line("14:06:01.000", "ACTIVITY_CREATE activity=CarVideoActivity"),
            line("14:06:02.000", "VIDEO_FORMAT size=0x0 mime=null item=live-tv-1")
        )
        assertTrue(verdict(opened.joinToString("\n")).contains("henüz video akışı başlamadı"))
        val playing = opened + line("14:06:05.000", "VIDEO_FORMAT size=1280x720 mime=video/avc item=live-tv-1")
        val summary = ProjectionDiag.summarize(playing.joinToString("\n"))
        assertTrue(summary.last().contains("video akışı başladı"))
        assertTrue(summary.any { it.contains("size=1280x720") })
    }

    @Test
    fun boundButWindowNeverOpened() {
        val log = listOf(
            line("14:07:00.000", "HOST_LOAD ok=true"),
            line("14:07:00.100", "SERVICE_BIND hostReady=true")
        ).joinToString("\n")
        assertTrue(verdict(log).contains("penceresi açılmadı"))
    }
}
