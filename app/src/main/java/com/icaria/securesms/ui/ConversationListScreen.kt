package com.icaria.securesms.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.icaria.securesms.R
import com.icaria.securesms.data.Contacts
import com.icaria.securesms.data.Conversation
import com.icaria.securesms.data.SmsRepository
import com.icaria.securesms.otp.OtpExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ConversationListScreen(
    roleHeld: Boolean,
    onRequestRole: () -> Unit,
    missingPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    onOpen: (Conversation) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val canRead = "android.permission.READ_SMS" !in missingPermissions
    val flow = remember(canRead) {
        if (canRead) SmsRepository.conversationsFlow(context) else flowOf(emptyList())
    }
    val conversations by flow.collectAsState(initial = emptyList())
    var toDelete by remember { mutableStateOf<Conversation?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                },
            )
        },
        floatingActionButton = {
            if (roleHeld) {
                ExtendedFloatingActionButton(
                    onClick = onNew,
                    icon = { Icon(Icons.AutoMirrored.Filled.Message, null) },
                    text = { Text(stringResource(R.string.new_message_fab)) },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (!roleHeld) {
                item {
                    Banner(
                        title = stringResource(R.string.banner_default_title),
                        text = stringResource(R.string.banner_default_text),
                        action = stringResource(R.string.use_as_sms_app),
                        onAction = onRequestRole,
                    )
                }
            }
            if (missingPermissions.isNotEmpty()) {
                item {
                    Banner(
                        title = stringResource(R.string.banner_perms_title),
                        text = stringResource(R.string.banner_perms_text),
                        action = stringResource(R.string.grant),
                        onAction = onRequestPermissions,
                    )
                }
            }
            if (canRead && conversations.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_messages),
                        Modifier.fillMaxWidth().padding(32.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(conversations, key = { it.threadId }) { c ->
                ConversationRow(
                    c,
                    Modifier.combinedClickable(
                        onClick = { onOpen(c) },
                        onLongClick = { if (roleHeld) toDelete = c },
                    ),
                )
                HorizontalDivider(Modifier.padding(start = 72.dp))
            }
        }
    }

    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_conversation_title)) },
            text = { Text(stringResource(R.string.delete_conversation_text, Contacts.displayName(context, c.address))) },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch { withContext(Dispatchers.IO) { SmsRepository.deleteThread(context, c.threadId) } }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ConversationRow(c: Conversation, modifier: Modifier) {
    val context = LocalContext.current
    val name = remember(c.address) { Contacts.displayName(context, c.address) }
    val code = remember(c.snippet) { OtpExtractor.extract(c.snippet) }
    val bold = if (c.unread > 0) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), fontWeight = bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Format.shortDate(c.date), style = MaterialTheme.typography.labelSmall, fontWeight = bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (code != null) {
                    CodeChip(code, Modifier.padding(end = 8.dp))
                }
                Text(
                    c.snippet,
                    Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun Avatar(name: String) {
    val letter = name.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: "#"
    Box(
        Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Banner(title: String, text: String, action: String, onAction: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Button(onClick = onAction) { Text(action) }
        }
    }
}
