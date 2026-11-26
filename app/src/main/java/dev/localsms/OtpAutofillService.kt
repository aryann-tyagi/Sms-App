package dev.localsms

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Intent
import android.os.CancellationSignal
import android.os.SystemClock
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import java.util.UUID

data class FillTicket(val id: AutofillId, val targetPackage: String, val expires: Long)

/** Ephemeral handles only: no code, SMS content, or screen structure is stored here. */
object FillTickets {
    private val tickets = mutableMapOf<String, FillTicket>()
    @Synchronized fun create(id: AutofillId, target: String): String {
        tickets.entries.removeAll { it.value.expires < SystemClock.elapsedRealtime() }
        if (tickets.size >= 16) tickets.clear()
        val token = UUID.randomUUID().toString()
        tickets[token] = FillTicket(id, target, SystemClock.elapsedRealtime() + 60_000)
        return token
    }
    @Synchronized fun get(token: String?): FillTicket? = tickets[token]?.takeIf { it.expires >= SystemClock.elapsedRealtime() }
    @Synchronized fun remove(token: String?) { tickets.remove(token) }
    @Synchronized fun clear() { tickets.clear() }
}

class OtpAutofillService : AutofillService() {
    @Suppress("DEPRECATION")
    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        if (cancellationSignal.isCanceled) return
        if (!Preferences(this).autofill || !Access.canRead(this)) { callback.onSuccess(null); return }
        val structure = request.fillContexts.lastOrNull()?.structure
        val target = structure?.activityComponent?.packageName
        if (structure == null || target == null || target == packageName) { callback.onSuccess(null); return }
        var visited = 0
        fun find(node: AssistStructure.ViewNode, depth: Int = 0): AutofillId? {
            // Do not infer an OTP field from passwords, labels, HTML, or numeric input types.
            if (++visited > 2_000 || depth > 64 || node.webDomain != null) return null
            if (node.isFocused && node.autofillType == View.AUTOFILL_TYPE_TEXT &&
                node.autofillHints.orEmpty().any { it.equals("smsOTPCode", true) || it.equals("oneTimeCode", true) }) return node.autofillId
            for (i in 0 until node.childCount) find(node.getChildAt(i), depth + 1)?.let { return it }
            return null
        }
        var field: AutofillId? = null
        for (i in 0 until structure.windowNodeCount) {
            field = find(structure.getWindowNodeAt(i).rootViewNode)
            if (field != null) break
        }
        if (field == null || cancellationSignal.isCanceled) { callback.onSuccess(null); return }
        val token = FillTickets.create(field, target)
        val pending = PendingIntent.getActivity(this, 0, Intent(this, OtpConsentActivity::class.java).apply {
            data = android.net.Uri.parse("localsms://fill/$token"); putExtra("token", token)
        }, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Choose a recent SMS code…")
        }
        val dataset = Dataset.Builder(presentation).setValue(field, null as AutofillValue?)
            .setAuthentication(pending.intentSender).build()
        if (!cancellationSignal.isCanceled) callback.onSuccess(FillResponse.Builder().addDataset(dataset).build())
        else FillTickets.remove(token)
    }
    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) { callback.onSuccess() }
}
