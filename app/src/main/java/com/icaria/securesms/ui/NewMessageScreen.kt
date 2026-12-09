package com.icaria.securesms.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.icaria.securesms.R
import com.icaria.securesms.data.Contacts
import com.icaria.securesms.data.SmsRepository
import com.icaria.securesms.sms.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    initialAddress: String?,
    initialBody: String?,
    canSend: Boolean,
    onBack: () -> Unit,
    onSent: (threadId: Long, address: String) -> Unit,
) {
    val context = LocalContext.current
    // Lo que se escribe en "Para": un número o parte de un nombre para buscar en los contactos.
    var query by rememberSaveable { mutableStateOf(initialAddress.orEmpty()) }
    // Contacto elegido (nombre y número); null si se escribe un número a mano.
    var picked by remember { mutableStateOf<Contacts.PhoneEntry?>(null) }
    var suggestions by remember { mutableStateOf<List<Contacts.PhoneEntry>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val address = picked?.number ?: query.trim()
    val validNumber = address.any { it.isDigit() } && address.none { it.isLetter() }

    LaunchedEffect(query, picked) {
        if (picked != null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150)
        suggestions = withContext(Dispatchers.IO) { Contacts.search(context, query) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_message_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        bottomBar = {
            Composer(
                enabled = canSend && validNumber,
                disabledReason = if (!canSend) stringResource(R.string.send_not_default) else stringResource(R.string.pick_contact),
                initialSubId = -1,
                initialText = initialBody.orEmpty(),
            ) { text, subId ->
                val to = address
                scope.launch {
                    val threadId = withContext(Dispatchers.IO) {
                        if (SmsSender.send(context, to, text, subId)) SmsRepository.threadIdFor(context, to) else null
                    }
                    if (threadId != null) onSent(threadId, to)
                    else Toast.makeText(context, context.getString(R.string.send_failed), Toast.LENGTH_SHORT).show()
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    picked = null
                },
                label = { Text(stringResource(R.string.new_message_to)) },
                supportingText = picked?.let { p -> { Text(p.number) } },
                singleLine = true,
                trailingIcon = {
                    // Vacía el campo y muestra toda la agenda aquí mismo, sin pasar por otras apps
                    // (en Xiaomi el selector del sistema ofrece hasta el explorador de archivos).
                    IconButton(onClick = {
                        picked = null
                        query = ""
                    }) { Icon(Icons.Filled.Contacts, stringResource(R.string.show_all_contacts)) }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (suggestions.isEmpty() && picked == null && !validNumber) {
                Text(
                    stringResource(if (query.isBlank()) R.string.no_contacts else R.string.no_match),
                    Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(suggestions, key = { it.number + it.name }) { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                picked = entry
                                query = entry.name
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(entry.name)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(entry.name, fontWeight = FontWeight.Medium)
                            Text(
                                listOf(entry.label, entry.number).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(start = 56.dp))
                }
            }
        }
    }
}
