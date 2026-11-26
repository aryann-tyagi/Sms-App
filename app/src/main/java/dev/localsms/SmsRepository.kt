package dev.localsms

import android.app.Activity
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

data class Sms(val id: Long, val thread: Long, val address: String, val body: String, val date: Long, val type: Int, val read: Boolean) {
    val incoming get() = type == Telephony.Sms.MESSAGE_TYPE_INBOX
}
data class Conversation(val id: Long, val latest: Sms, val unread: Int, val displayName: String = latest.address)

class SmsRepository(private val context: Context) {
    private val resolver = context.contentResolver
    fun messages(thread: Long? = null, since: Long? = null, limit: Int = Int.MAX_VALUE): List<Sms> {
        if (!Access.canRead(context)) return emptyList()
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (thread != null) { clauses += "thread_id = ?"; args += thread.toString() }
        if (since != null) { clauses += "date >= ? AND type = ?"; args += since.toString(); args += "1" }
        return buildList {
            resolver.query(Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date", "type", "read"),
                clauses.takeIf { it.isNotEmpty() }?.joinToString(" AND "),
                args.takeIf { it.isNotEmpty() }?.toTypedArray(), "date DESC, _id DESC")?.use { cursor ->
                while (size < limit && cursor.moveToNext()) add(Sms(cursor.getLong(0), cursor.getLong(1), cursor.getString(2).orEmpty(),
                    cursor.getString(3).orEmpty(), cursor.getLong(4), cursor.getInt(5), cursor.getInt(6) != 0))
            }
        }
    }
    fun conversations(): List<Conversation> {
        if (!Access.canRead(context)) return emptyList()
        val result = linkedMapOf<Long, Conversation>()
        checkNotNull(resolver.query(Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "body", "date", "type", "read"),
            null, null, "date DESC, _id DESC")) { "SMS provider unavailable" }.use { c ->
            while (c.moveToNext()) {
                val thread = c.getLong(1)
                val unread = c.getInt(5) == Telephony.Sms.MESSAGE_TYPE_INBOX && c.getInt(6) == 0
                val old = result[thread]
                if (old == null) {
                    val sms = Sms(c.getLong(0), thread, c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getLong(4), c.getInt(5), c.getInt(6) != 0)
                    result[thread] = Conversation(thread, sms, if (unread) 1 else 0)
                } else if (unread) result[thread] = old.copy(unread = old.unread + 1)
            }
        }
        return result.values.toList()
    }

    fun message(id: Long): Sms? {
        if (!Access.canRead(context)) return null
        return resolver.query(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id),
            arrayOf("_id", "thread_id", "address", "body", "date", "type", "read"), null, null, null)?.use { c ->
            if (!c.moveToFirst()) null else Sms(c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getLong(4), c.getInt(5), c.getInt(6) != 0)
        }
    }
    fun markRead(thread: Long) {
        if (!Access.canRead(context)) return
        resolver.update(Telephony.Sms.CONTENT_URI, ContentValues().apply { put("read", 1); put("seen", 1) }, "thread_id = ? AND read = 0", arrayOf(thread.toString()))
        Notices.cancel(context, thread)
    }
    fun insertIncoming(address: String, body: String, sentAt: Long, subscription: Int): Sms {
        check(Access.isDefault(context))
        // The SMS provider assigns the canonical thread during insert. An extra
        // lookup before insert would make storage depend on a second provider call.
        val now = System.currentTimeMillis()
        val uri = requireNotNull(resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
            put("address", address); put("body", body); put("date", now); put("date_sent", sentAt)
            put("read", 0); put("seen", 0); if (subscription >= 0) put("sub_id", subscription)
        })) { "Could not save incoming SMS" }
        val id = ContentUris.parseId(uri)
        IncomingChanges.saved.tryEmit(Unit)
        val thread = runCatching { resolver.query(uri, arrayOf("thread_id"), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null } }.getOrNull() ?: -1L
        return Sms(id, thread, address, body, now, Telephony.Sms.MESSAGE_TYPE_INBOX, false)
    }

    @Suppress("DEPRECATION")
    fun send(address: String, body: String, selectedSim: Int? = null): Long {
        check(Access.canSend(context)) { "Choose Foldnote as default and allow SMS permission first." }
        require(MessageRules.validRecipient(address)) { "Enter one phone number or short code." }
        require(body.isNotBlank() && body.length <= 10_000) { "Enter a message of 1–10,000 characters." }
        val subscription = selectedSim ?: SubscriptionManager.getDefaultSmsSubscriptionId()
        if (selectedSim != null) check(activeSmsLines(context).any { it.id == selectedSim }) {
            "The selected SIM is unavailable. Choose an active SIM before sending."
        }
        // isValidSubscriptionId is only public from API 29; keep API 26–28 supported.
        check(subscription > SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscription != Int.MAX_VALUE) { "Choose a default SMS SIM in Android Settings first." }
        val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java).createForSubscriptionId(subscription)
            else SmsManager.getSmsManagerForSubscriptionId(subscription)
        val parts = manager.divideMessage(body)
        val thread = Telephony.Threads.getOrCreateThreadId(context, address)
        val uri = requireNotNull(resolver.insert(Telephony.Sms.Outbox.CONTENT_URI, ContentValues().apply {
            put("address", address); put("body", body); put("date", System.currentTimeMillis()); put("read", 1)
            put("thread_id", thread); put("sub_id", subscription)
        })) { "Could not save outgoing SMS." }
        val id = ContentUris.parseId(uri)
        val sent = ArrayList(parts.indices.map { index ->
            val intent = Intent(context, SentReceiver::class.java).apply {
                data = Uri.parse("localsms://sent/$id/$index")
                putExtra("id", id); putExtra("part", index); putExtra("count", parts.size)
            }
            PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        })
        try { manager.sendMultipartTextMessage(address.trim(), null, parts, sent, null) }
        catch (e: Exception) {
            resolver.update(uri, ContentValues().apply { put("type", Telephony.Sms.MESSAGE_TYPE_FAILED) }, null, null)
            throw IllegalStateException("SMS could not be sent. Check SIM, SMS permission, and cellular service.", e)
        }
        return thread
    }

    // Runs on Dispatchers.IO inside goAsync: persist before releasing the broadcast.
    @SuppressLint("ApplySharedPref")
    fun sentResult(id: Long, part: Int, count: Int, result: Int) = synchronized(sendLock) {
        if (!Access.isDefault(context) || id < 0 || part !in 0 until count) return@synchronized
        val row = message(id) ?: return@synchronized
        if (row.type != Telephony.Sms.MESSAGE_TYPE_OUTBOX) return@synchronized
        val prefs = context.getSharedPreferences("send_receipts", Context.MODE_PRIVATE)
        val progress = SendProgress.record(prefs.getStringSet(id.toString(), emptySet()).orEmpty(), part, count, result == Activity.RESULT_OK)
        if (progress.finished) {
            resolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), ContentValues().apply {
                put("type", if (progress.failed) Telephony.Sms.MESSAGE_TYPE_FAILED else Telephony.Sms.MESSAGE_TYPE_SENT)
                put("error_code", if (progress.failed) result else 0)
            }, null, null)
            prefs.edit().remove(id.toString()).commit()
            if (result != Activity.RESULT_OK) Notices.problem(context, "SMS not fully sent", "Open Foldnote to review. Some parts may have been sent.")
        } else prefs.edit().putStringSet(id.toString(), progress.completed).commit()
    }
    companion object { private val sendLock = Any() }
}
