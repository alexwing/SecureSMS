package com.icaria.securesms.data

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class Conversation(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val date: Long,
    val unread: Int,
    val lastSubId: Int,
)

data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Boolean,
    val subId: Int,
) {
    val incoming: Boolean get() = type == Telephony.Sms.MESSAGE_TYPE_INBOX
    val failed: Boolean get() = type == Telephony.Sms.MESSAGE_TYPE_FAILED
    val pending: Boolean
        get() = type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED
}

/**
 * Acceso al proveedor de SMS del sistema. Como app por defecto, somos quienes escriben en él:
 * así el historial es el mismo que veían las otras apps y nada se pierde si se vuelve atrás.
 */
object SmsRepository {

    private val SMS_URI: Uri = Telephony.Sms.CONTENT_URI

    private val PROJECTION = arrayOf(
        Telephony.Sms._ID,
        Telephony.Sms.THREAD_ID,
        Telephony.Sms.ADDRESS,
        Telephony.Sms.BODY,
        Telephony.Sms.DATE,
        Telephony.Sms.TYPE,
        Telephony.Sms.READ,
        Telephony.Sms.SUBSCRIPTION_ID,
    )

    /** Emite cada vez que cambia algo en content://sms. */
    fun changes(context: Context): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        context.contentResolver.registerContentObserver(SMS_URI, true, observer)
        // Algunas ROM solo notifican en content://mms-sms/.
        context.contentResolver.registerContentObserver(
            Uri.parse("content://mms-sms/"), true, observer,
        )
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    fun conversationsFlow(context: Context): Flow<List<Conversation>> =
        changes(context).map { conversations(context) }.flowOn(Dispatchers.IO)

    fun messagesFlow(context: Context, threadId: Long): Flow<List<Message>> =
        changes(context).map { messages(context, threadId) }.flowOn(Dispatchers.IO)

    fun conversations(context: Context): List<Conversation> {
        val latest = LinkedHashMap<Long, Message>()
        val unread = HashMap<Long, Int>()
        query(context, null, null, "${Telephony.Sms.DATE} DESC") { m ->
            if (m.threadId !in latest) latest[m.threadId] = m
            if (m.incoming && !m.read) unread[m.threadId] = (unread[m.threadId] ?: 0) + 1
        }
        return latest.values.map {
            Conversation(
                threadId = it.threadId,
                address = it.address,
                snippet = it.body,
                date = it.date,
                unread = unread[it.threadId] ?: 0,
                lastSubId = it.subId,
            )
        }
    }

    fun messages(context: Context, threadId: Long): List<Message> {
        val out = ArrayList<Message>()
        query(
            context,
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString()),
            "${Telephony.Sms.DATE} ASC",
        ) { out += it }
        return out
    }

    fun message(context: Context, uri: Uri): Message? {
        var found: Message? = null
        context.contentResolver.query(uri, PROJECTION, null, null, null)?.use { c ->
            if (c.moveToFirst()) found = c.toMessage()
        }
        return found
    }

    fun threadIdFor(context: Context, address: String): Long =
        Telephony.Threads.getOrCreateThreadId(context, address)

    /** Guarda un SMS recibido. Devuelve la URI insertada (o null si el proveedor lo rechaza). */
    fun insertIncoming(
        context: Context,
        address: String,
        body: String,
        sentAt: Long,
        subId: Int,
        serviceCenter: String?,
        protocol: Int,
    ): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, sentAt)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            put(Telephony.Sms.PROTOCOL, protocol)
            if (serviceCenter != null) put(Telephony.Sms.SERVICE_CENTER, serviceCenter)
        }
        return context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
    }

    /** Guarda un SMS saliente en la bandeja de salida; el receptor de envío lo pasa a enviado o fallido. */
    fun insertOutgoing(context: Context, address: String, body: String, subId: Int): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
        }
        return context.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, values)
    }

    fun setType(context: Context, uri: Uri, type: Int, errorCode: Int = 0) {
        val values = ContentValues().apply {
            put(Telephony.Sms.TYPE, type)
            if (errorCode != 0) put(Telephony.Sms.ERROR_CODE, errorCode)
        }
        context.contentResolver.update(uri, values, null, null)
    }

    fun markThreadRead(context: Context, threadId: Long) {
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        context.contentResolver.update(
            SMS_URI,
            values,
            "${Telephony.Sms.THREAD_ID} = ? AND (${Telephony.Sms.READ} = 0 OR ${Telephony.Sms.SEEN} = 0)",
            arrayOf(threadId.toString()),
        )
    }

    fun deleteThread(context: Context, threadId: Long) {
        context.contentResolver.delete(
            SMS_URI, "${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()),
        )
    }

    fun deleteMessage(context: Context, id: Long) {
        context.contentResolver.delete(Uri.withAppendedPath(SMS_URI, id.toString()), null, null)
    }

    private inline fun query(
        context: Context,
        selection: String?,
        args: Array<String>?,
        order: String,
        each: (Message) -> Unit,
    ) {
        context.contentResolver.query(SMS_URI, PROJECTION, selection, args, order)?.use { c ->
            while (c.moveToNext()) each(c.toMessage())
        }
    }

    private fun android.database.Cursor.toMessage() = Message(
        id = getLong(0),
        threadId = getLong(1),
        address = getString(2).orEmpty(),
        body = getString(3).orEmpty(),
        date = getLong(4),
        type = getInt(5),
        read = getInt(6) != 0,
        subId = if (isNull(7)) -1 else getInt(7),
    )
}
