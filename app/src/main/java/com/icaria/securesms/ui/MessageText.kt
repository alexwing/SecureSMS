package com.icaria.securesms.ui

import android.content.Context
import android.content.Intent
import android.util.Patterns
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.icaria.securesms.R
import com.icaria.securesms.links.LinkSafety
import com.icaria.securesms.links.LinkViewerActivity
import com.icaria.securesms.otp.Clipboard

/**
 * Texto de un SMS. Los enlaces se resaltan pero nunca se abren directamente: al tocarlos se
 * muestra el dominio real y los avisos, y solo se abren en el visor sin JavaScript.
 */
@Composable
fun MessageText(body: String, color: Color, modifier: Modifier = Modifier) {
    var pendingLink by remember { mutableStateOf<String?>(null) }
    val linkStyle = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium))
    val text = remember(body) {
        buildAnnotatedString {
            var last = 0
            val m = Patterns.WEB_URL.matcher(body)
            while (m.find()) {
                val raw = m.group()
                if (LinkSafety.normalize(raw) == null) continue
                append(body.substring(last, m.start()))
                withLink(LinkAnnotation.Clickable(tag = raw, styles = linkStyle) { pendingLink = raw }) {
                    append(raw)
                }
                last = m.end()
            }
            append(body.substring(last))
        }
    }
    SelectionContainer(modifier) {
        Text(text, color = color, style = MaterialTheme.typography.bodyLarge)
    }
    pendingLink?.let { raw -> LinkDialog(raw) { pendingLink = null } }
}

@Composable
private fun LinkDialog(raw: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val report = remember(raw) { LinkSafety.analyze(raw) }
    if (report == null) {
        onDismiss()
        return
    }
    val domain = LinkSafety.registrableDomain(report.asciiHost)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.link_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.link_real_domain), style = MaterialTheme.typography.labelMedium)
                Text(
                    buildAnnotatedString {
                        val host = report.asciiHost
                        val idx = host.lastIndexOf(domain)
                        if (idx > 0) append(host.substring(0, idx))
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)) {
                            append(if (idx >= 0) domain else host)
                        }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                )
                Text(stringResource(R.string.link_full), style = MaterialTheme.typography.labelMedium)
                SelectionContainer {
                    Text(report.url, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
                report.warnings.forEach { w ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(warningText(w), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    stringResource(R.string.link_sandbox_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                openSandboxed(context, report.url)
            }) { Text(stringResource(R.string.link_open_no_js)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    Clipboard.copy(context, context.getString(R.string.clip_label_link), report.url)
                    Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) { Text(stringResource(R.string.copy)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Texto localizado de un aviso de [LinkSafety]; el análisis en sí no depende de Android. */
@Composable
private fun warningText(w: LinkSafety.Warning): String = when (w) {
    LinkSafety.Warning.Http -> stringResource(R.string.warning_http)
    is LinkSafety.Warning.Punycode -> stringResource(R.string.warning_punycode, w.unicodeHost)
    LinkSafety.Warning.MixedScripts -> stringResource(R.string.warning_mixed_scripts)
    LinkSafety.Warning.IpAddress -> stringResource(R.string.warning_ip)
    LinkSafety.Warning.Shortener -> stringResource(R.string.warning_shortener)
    is LinkSafety.Warning.UserInfo -> stringResource(R.string.warning_userinfo, w.host)
    is LinkSafety.Warning.Port -> stringResource(R.string.warning_port, w.port)
    is LinkSafety.Warning.ManySubdomains -> stringResource(R.string.warning_subdomains, w.host)
    is LinkSafety.Warning.SuspiciousTld -> stringResource(R.string.warning_tld, w.tld)
}

fun openSandboxed(context: Context, url: String) {
    context.startActivity(
        Intent(context, LinkViewerActivity::class.java)
            .putExtra(LinkViewerActivity.EXTRA_URL, url)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
    )
}

/** Chip con el código detectado: un toque lo copia. */
@Composable
fun CodeChip(code: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AssistChip(
        onClick = {
            Clipboard.copyCode(context, code)
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, context.getString(R.string.code_copied, code), Toast.LENGTH_SHORT).show()
            }
        },
        label = { Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
        leadingIcon = { Icon(Icons.Filled.ContentCopy, stringResource(R.string.copy_code), Modifier.padding(0.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = modifier,
    )
}
