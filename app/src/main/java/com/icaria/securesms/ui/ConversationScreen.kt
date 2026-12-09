package com.icaria.securesms.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.icaria.securesms.R
import com.icaria.securesms.data.Contacts
import com.icaria.securesms.data.Message
import com.icaria.securesms.data.SmsRepository
import com.icaria.securesms.notify.Notifier
import com.icaria.securesms.otp.Clipboard
import com.icaria.securesms.otp.OtpExtractor
import com.icaria.securesms.sms.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(threadId: Long, address: String, canSend: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val messages by remember(threadId) { SmsRepository.messagesFlow(context, threadId) }
        .collectAsState(initial = emptyList())
    val target = address.ifBlank { messages.lastOrNull()?.address.orEmpty() }
    val name = remember(target) { Contacts.displayName(context, target) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.size - 1)
        if (messages.any { it.incoming && !it.read }) {
            withContext(Dispatchers.IO) { SmsRepository.markThreadRead(context, threadId) }
        }
        Notifier.cancelThread(context, threadId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(name)
                        if (name != target) Text(target, style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        bottomBar = {
            Composer(
                enabled = canSend && isReplyable(target),
                disabledReason = when {
                    !canSend -> stringResource(R.string.reply_not_default)
                    !isReplyable(target) -> stringResource(R.string.reply_alphanumeric, target)
                    else -> null
                },
                initialSubId = messages.lastOrNull { it.subId >= 0 }?.subId ?: -1,
            ) { text, subId ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { SmsSender.send(context, target, text, subId) }
                    if (!ok) Toast.makeText(context, context.getString(R.string.send_failed), Toast.LENGTH_SHORT).show()
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { MessageBubble(it) }
        }
    }
}

/** Los remitentes alfanuméricos ("BBVA", "Google") no admiten respuesta. */
private fun isReplyable(address: String) = address.any { it.isDigit() } && address.none { it.isLetter() }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(m: Message) {
    val context = LocalContext.current
    val code = remember(m.body) { if (m.incoming) OtpExtractor.extract(m.body) else null }
    var menu by remember { mutableStateOf(false) }
    val sendingLabel = stringResource(R.string.msg_sending)
    val notSentLabel = stringResource(R.string.msg_not_sent)
    val scope = rememberCoroutineScope()
    val bg = when {
        m.failed -> MaterialTheme.colorScheme.errorContainer
        m.incoming -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val fg = when {
        m.failed -> MaterialTheme.colorScheme.onErrorContainer
        m.incoming -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.incoming) Alignment.CenterStart else Alignment.CenterEnd) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(bg, RoundedCornerShape(16.dp))
                .combinedClickable(onClick = {}, onLongClick = { menu = true })
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (code != null) CodeChip(code)
            MessageText(m.body, fg)
            Text(
                buildString {
                    append(Format.dateTime(m.date))
                    if (m.pending) append(" · ").append(sendingLabel)
                    if (m.failed) append(" · ").append(notSentLabel)
                },
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.7f),
            )
        }
    }
    if (menu) {
        AlertDialog(
            onDismissRequest = { menu = false },
            title = { Text(stringResource(R.string.message_title)) },
            confirmButton = {
                TextButton(onClick = {
                    Clipboard.copy(context, context.getString(R.string.clip_label_sms), m.body)
                    menu = false
                }) { Text(stringResource(R.string.copy_text)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    menu = false
                    scope.launch { withContext(Dispatchers.IO) { SmsRepository.deleteMessage(context, m.id) } }
                }) { Text(stringResource(R.string.delete)) }
            },
        )
    }
}

@Composable
fun Composer(
    enabled: Boolean,
    disabledReason: String?,
    initialSubId: Int,
    initialText: String = "",
    onSend: (String, Int) -> Unit,
) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(initialText) }
    val sims = remember { SmsSender.activeSims(context) }
    var simIndex by remember(initialSubId, sims) {
        mutableIntStateOf(sims.indexOfFirst { it.subId == initialSubId }.coerceAtLeast(0))
    }
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(8.dp)) {
            if (!enabled && disabledReason != null) {
                Text(disabledReason, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sims.size > 1) {
                    TextButton(onClick = { simIndex = (simIndex + 1) % sims.size }) {
                        Icon(Icons.Filled.SimCard, null)
                        Text("${sims[simIndex].label.take(5)}")
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.message_hint)) },
                    maxLines = 5,
                )
                FilledIconButton(
                    onClick = {
                        val t = text
                        if (t.isNotBlank()) {
                            onSend(t, sims.getOrNull(simIndex)?.subId ?: -1)
                            text = ""
                        }
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.padding(start = 8.dp),
                ) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send)) }
            }
        }
    }
}
