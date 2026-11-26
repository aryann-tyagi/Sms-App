package dev.localsms

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.SubscriptionManager
import android.util.LruCache

data class SmsLine(val id: Int, val label: String)

/** Let Android match country codes and local number formatting. Cache misses, too. */
class PhoneDirectory(private val context: Context) {
    private val names = LruCache<String, String>(2048)
    fun clear() { names.evictAll() }

    fun name(address: String): String {
        if (!Access.granted(context, Manifest.permission.READ_CONTACTS) ||
            address.none(Char::isDigit) || address.any(Char::isLetter)) return address
        names.get(address)?.let { return it }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        val result = try {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (_: RuntimeException) { return address }
        return (result?.takeIf { it.isNotBlank() } ?: address).also { names.put(address, it) }
    }
}

@SuppressLint("MissingPermission")
fun activeSmsLines(context: Context): List<SmsLine> {
    if (!Access.granted(context, Manifest.permission.READ_PHONE_STATE)) return emptyList()
    return try {
        context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
            .filter { it.subscriptionId >= 0 }.map {
                val slot = if (it.simSlotIndex >= 0) "SIM ${it.simSlotIndex + 1}" else "SIM"
                val name = it.displayName?.toString()?.trim().orEmpty()
                SmsLine(it.subscriptionId, if (name.isEmpty() || name == slot) slot else "$slot · $name")
            }
    } catch (_: RuntimeException) { emptyList() }
}
