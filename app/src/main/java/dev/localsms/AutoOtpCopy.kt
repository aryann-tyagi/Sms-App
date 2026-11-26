package dev.localsms

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager

/** Only called for a newly stored SMS, never when querying or opening old messages. */
object AutoOtpCopy {
    enum class Result { REQUESTED, DISABLED, LOCKED, NOT_ELIGIBLE, UNAVAILABLE }

    fun onIncoming(context: Context, message: Sms): Result {
        if (!Preferences(context).autoCopy) return Result.DISABLED
        if (!Access.canRead(context) || !message.incoming ||
            !MessageRules.recent(message.date, System.currentTimeMillis())) return Result.NOT_ELIGIBLE
        val otp = MessageRules.otp(message.body) ?: return Result.NOT_ELIGIBLE
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard.isDeviceLocked || keyguard.isKeyguardLocked ||
            !context.getSystemService(PowerManager::class.java).isInteractive) return Result.LOCKED
        return try {
            // WRITE_CLIPBOARD permits background writes in AOSP. Do not read another
            // app's clipboard, launch a window, or claim OEM acceptance was verified.
            PrivateClipboard.copy(context, otp)
            Result.REQUESTED
        } catch (_: RuntimeException) { Result.UNAVAILABLE }
    }
}
