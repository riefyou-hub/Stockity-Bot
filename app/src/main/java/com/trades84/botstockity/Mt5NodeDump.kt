package com.trades84.botstockity

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Diagnostik READ-ONLY: merekam susunan elemen layar aplikasi lain (mis. layar "Order Baru" MT5)
 * supaya tombol/kolom yang perlu ditekan bisa dipastikan. Tidak menekan atau mengisi apa pun.
 */
object Mt5NodeDump {
    private const val MAX_NODES = 700
    private const val MAX_CHARS = 40_000
    private val email = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
    private val longNumber = Regex("\\d{7,}")

    fun redact(text: CharSequence?): String =
        text.toString().replace(email, "[REDACTED]").replace(longNumber) { "[NUM len=" + it.value.length + "]" }

    fun dump(service: AccessibilityService): String {
        val sb = StringBuilder()
        sb.append("MT5 NODE DUMP ").append(java.util.Date()).append('\n')
        var count = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (count >= MAX_NODES || sb.length >= MAX_CHARS) return
            count++
            val r = Rect()
            node.getBoundsInScreen(r)
            val flags = buildString {
                if (node.isClickable) append('C')
                if (node.isEnabled) append('E')
                if (node.isEditable) append('I')
                if (node.isCheckable) append('K')
                if (node.isChecked) append('X')
                if (node.isFocusable) append('F')
                if (node.isScrollable) append('S')
            }
            sb.append("  ".repeat(depth.coerceAtMost(30)))
            sb.append(node.className?.toString()?.substringAfterLast('.') ?: "?")
            node.viewIdResourceName?.let { sb.append(" id=").append(it.substringAfter(":id/")) }
            if (!node.isPassword) node.text?.let { sb.append(" text=\"").append(redact(it)).append('"') }
            node.contentDescription?.let { sb.append(" desc=\"").append(redact(it)).append('"') }
            sb.append(" [").append(flags).append("] ").append(r.toShortString()).append('\n')
            for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, depth + 1) }
        }
        for (window in service.windows) {
            val root = window.root ?: continue
            val pkg = root.packageName?.toString() ?: "?"
            if (pkg == service.packageName) continue   // lewati panel kita sendiri
            sb.append("== window type=").append(window.type).append(" pkg=").append(pkg)
                .append(" active=").append(window.isActive).append('\n')
            walk(root, 0)
        }
        if (count == 0) sb.append("Tidak ada jendela aplikasi lain yang terbaca.\n")
        if (sb.length >= MAX_CHARS) sb.append("\n[dipotong]")
        return sb.toString()
    }
}
