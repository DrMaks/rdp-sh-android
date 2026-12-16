package sh.rdp.android.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Copies [text] to the Android system clipboard using [ClipboardManager].
 * When [isSensitive] is true, attaches [ClipDescription.EXTRA_IS_SENSITIVE] on API 33+
 * (and the equivalent string extra on older versions) so secrets are masked in clipboard previews.
 */
fun copyToClipboard(
    context: Context,
    label: String,
    text: String,
    isSensitive: Boolean = false
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    if (isSensitive) {
        val extras = PersistableBundle().apply {
            val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            }
            putBoolean(key, true)
        }
        clip.description.extras = extras
    }
    cm.setPrimaryClip(clip)
}

/**
 * Reads plain text from the Android system clipboard, or returns null if empty/unavailable.
 */
fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0)?.coerceToText(context)?.toString()
}

/**
 * Validates that [rawUrl] uses the HTTPS scheme with a non-blank host before launching
 * an external [Intent.ACTION_VIEW]. Returns true if the intent was launched successfully.
 */
fun openSafeHttpsUrl(context: Context, rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
        return false
    }
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.isSuccess
}

/**
 * No-op [HapticFeedback] implementation provided via `LocalHapticFeedback` when the user
 * disables haptic feedback in Settings.
 */
object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}
