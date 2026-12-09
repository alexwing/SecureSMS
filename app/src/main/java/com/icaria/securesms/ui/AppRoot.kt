package com.icaria.securesms.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

sealed interface Screen {
    data object List : Screen
    data class Thread(val threadId: Long, val address: String) : Screen
    data class New(val address: String?, val body: String?) : Screen
    data object Settings : Screen
}

@Composable
fun AppRoot(launch: Launch?, onLaunchConsumed: () -> Unit) {
    var screen by remember { mutableStateOf<Screen>(Screen.List) }
    val role = rememberSmsRole()
    val permissions = rememberRuntimePermissions(role.held)

    LaunchedEffect(launch) {
        when (launch) {
            is Launch.Thread -> screen = Screen.Thread(launch.threadId, launch.address)
            is Launch.Compose -> screen = Screen.New(launch.address, launch.body)
            null -> Unit
        }
        if (launch != null) onLaunchConsumed()
    }

    BackHandler(enabled = screen != Screen.List) { screen = Screen.List }

    when (val s = screen) {
        Screen.List -> ConversationListScreen(
            roleHeld = role.held,
            onRequestRole = role.request,
            missingPermissions = permissions.missing,
            onRequestPermissions = permissions.request,
            onOpen = { screen = Screen.Thread(it.threadId, it.address) },
            onNew = { screen = Screen.New(null, null) },
            onSettings = { screen = Screen.Settings },
        )
        is Screen.Thread -> ConversationScreen(
            threadId = s.threadId,
            address = s.address,
            canSend = role.held,
            onBack = { screen = Screen.List },
        )
        is Screen.New -> NewMessageScreen(
            initialAddress = s.address,
            initialBody = s.body,
            canSend = role.held,
            onBack = { screen = Screen.List },
            onSent = { threadId, address -> screen = Screen.Thread(threadId, address) },
        )
        Screen.Settings -> SettingsScreen(
            roleHeld = role.held,
            onRequestRole = role.request,
            onBack = { screen = Screen.List },
        )
    }
}

class RoleState(val held: Boolean, val request: () -> Unit)

@Composable
fun rememberSmsRole(): RoleState {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var held by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_SMS)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        held = roleManager.isRoleHeld(RoleManager.ROLE_SMS)
    }
    LifecycleResumeEffect(Unit) {
        held = roleManager.isRoleHeld(RoleManager.ROLE_SMS)
        onPauseOrDispose { }
    }
    return RoleState(held) {
        if (roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
            launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
        }
    }
}

class PermissionState(val missing: List<String>, val request: () -> Unit)

/** Permisos que el rol no concede solo: notificaciones, contactos y estado del teléfono (doble SIM). */
@Composable
fun rememberRuntimePermissions(roleHeld: Boolean): PermissionState {
    val context = LocalContext.current
    val wanted = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.SEND_SMS)
        }
    }
    var missing by remember { mutableStateOf(missingOf(context, wanted)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = missingOf(context, wanted)
    }
    LifecycleResumeEffect(roleHeld) {
        missing = missingOf(context, wanted)
        onPauseOrDispose { }
    }
    return PermissionState(missing) { launcher.launch(missing.toTypedArray()) }
}

private fun missingOf(context: Context, wanted: List<String>) =
    wanted.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
