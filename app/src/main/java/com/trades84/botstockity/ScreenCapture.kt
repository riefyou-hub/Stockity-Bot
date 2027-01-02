package com.trades84.botstockity

import android.graphics.Bitmap
import android.view.Display
import android.accessibilityservice.AccessibilityService

/** Memotret seluruh layar apa pun aplikasinya. Panel harus sudah dilepas sebelum dipanggil. */
fun AccessibilityService.captureScreen(callback: (Bitmap?, String?) -> Unit) {
    if (android.os.Build.VERSION.SDK_INT < 30) {
        callback(null, "Perlu Android 11 atau lebih baru")
        return
    }
    val result = object : AccessibilityService.TakeScreenshotCallback {
        override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
            val buffer = screenshot.hardwareBuffer
            val copy = runCatching {
                Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
            buffer.close()
            callback(copy, if (copy == null) "Gagal membaca tangkapan layar" else null)
        }

        override fun onFailure(errorCode: Int) {
            callback(null, "Screenshot gagal (kode $errorCode). Tunggu sebentar, lalu Scan lagi.")
        }
    }
    runCatching { takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, result) }
        .onFailure { callback(null, "Screenshot gagal: ${it.message}") }
}

/** Android 14+: potret jendela aplikasi di belakang panel saja, sehingga panel tidak perlu dilepas. */
@android.annotation.TargetApi(34)
fun AccessibilityService.captureAppWindow(callback: (Bitmap?, String?) -> Unit) {
    val apps = windows.filter {
        it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
            it.root?.packageName?.toString() != packageName
    }
    val target = apps.firstOrNull { it.isActive || it.isFocused } ?: apps.maxByOrNull { it.layer }
    if (target == null) {
        callback(null, "Jendela aplikasi tidak ditemukan")
        return
    }
    val result = object : AccessibilityService.TakeScreenshotCallback {
        override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
            val buffer = screenshot.hardwareBuffer
            val copy = runCatching {
                Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
            buffer.close()
            callback(copy, if (copy == null) "Gagal membaca tangkapan layar" else null)
        }

        override fun onFailure(errorCode: Int) {
            callback(null, "Screenshot gagal (kode $errorCode)")
        }
    }
    runCatching { takeScreenshotOfWindow(target.id, mainExecutor, result) }
        .onFailure { callback(null, "Screenshot gagal: ${it.message}") }
}
