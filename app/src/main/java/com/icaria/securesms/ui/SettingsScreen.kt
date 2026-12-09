package com.icaria.securesms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.icaria.securesms.R
import com.icaria.securesms.data.Prefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(roleHeld: Boolean, onRequestRole: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var autoCopy by remember { mutableStateOf(Prefs.autoCopyCodes(context)) }
    var images by remember { mutableStateOf(Prefs.sandboxLoadImages(context)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!roleHeld) {
                Banner(
                    title = stringResource(R.string.not_default_title),
                    text = stringResource(R.string.not_default_text),
                    action = stringResource(R.string.use_as_sms_app),
                    onAction = onRequestRole,
                )
            }
            Toggle(
                stringResource(R.string.auto_copy_title),
                stringResource(R.string.auto_copy_desc),
                autoCopy,
            ) { autoCopy = it; Prefs.setAutoCopyCodes(context, it) }
            HorizontalDivider()
            Toggle(
                stringResource(R.string.images_title),
                stringResource(R.string.images_desc),
                images,
            ) { images = it; Prefs.setSandboxLoadImages(context, it) }
            HorizontalDivider()
            Text(stringResource(R.string.protection_title), fontWeight = FontWeight.Bold)
            Text(
                listOf(
                    R.string.protection_links,
                    R.string.protection_mms,
                    R.string.protection_lock,
                    R.string.protection_offline,
                    R.string.protection_retriever,
                ).map { stringResource(it) }.joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Toggle(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
