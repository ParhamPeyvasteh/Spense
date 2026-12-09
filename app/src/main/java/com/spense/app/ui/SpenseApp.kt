package com.spense.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spense.app.data.BankEntry
import com.spense.app.data.BankRepository
import com.spense.app.sms.TransactionNotifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SpenseApp(repository: BankRepository, requestedEntry: Long?, onEntryConsumed: () -> Unit) {
    val state by repository.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<BankEntry?>(null) }
    var importOpen by remember { mutableStateOf(false) }
    var permissionVersion by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionVersion++
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionVersion++
                repository.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val smsAllowed = remember(permissionVersion) {
        listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS).all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    val notificationsAllowed = remember(permissionVersion) { TransactionNotifications.enabled(context) }
    fun openAppSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            context.startActivity(TransactionNotifications.settingsIntent(context))
        }
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            repository.dismissNotice()
        }
    }
    LaunchedEffect(requestedEntry) {
        requestedEntry?.let { id ->
            editingId = id
            onEntryConsumed()
        }
    }
    LaunchedEffect(editingId) {
        editing = editingId?.let { id -> withContext(Dispatchers.IO) { repository.findEntry(id) } }
    }
    val showSetup = setupOpen || !state.settings.configured
    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (state.settings.configured) {
                NavigationBar(containerColor = Paper, tonalElevation = 0.dp) {
                    NavigationBarItem(selected = !showSetup, onClick = { setupOpen = false },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) }, label = { Text("Activity") })
                    NavigationBarItem(selected = showSetup, onClick = { setupOpen = true },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) }, label = { Text("Bank setup") })
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state.loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (showSetup) {
                BankSetup(
                    settings = state.settings,
                    smsAllowed = smsAllowed,
                    notificationsAllowed = notificationsAllowed,
                    importing = state.importing,
                    onSmsPermission = { permissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) },
                    onNotificationPermission = ::requestNotifications,
                    onAppSettings = ::openAppSettings,
                    loadSenders = { withContext(Dispatchers.IO) { repository.recentSenders() } },
                    onSave = { repository.saveSettings(it); setupOpen = false },
                    onImport = { importOpen = true },
                    onReparse = repository::reparseReviews,
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                )
            } else {
                LedgerScreen(
                    state = state,
                    smsAllowed = smsAllowed,
                    notificationsAllowed = notificationsAllowed,
                    onSetup = { setupOpen = true },
                    onNotifications = ::requestNotifications,
                    onImport = { importOpen = true },
                    onEdit = { editingId = it.id },
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                )
            }
        }
    }
    editing?.takeIf { it.id == editingId }?.let { entry ->
        EntryEditor(entry,
            onDismiss = { editingId = null },
            onSave = { kind, amount, balance, reason ->
                repository.updateEntry(entry.id, kind, amount, balance, reason)
                editingId = null
            })
    }
    if (importOpen) {
        var selectedDays by rememberSaveable { mutableIntStateOf(90) }
        AlertDialog(
            onDismissRequest = { importOpen = false },
            title = { Text("Bring in your bank history") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Only messages from ${state.settings.sender} will be saved. Existing entries and reasons are kept. Past transactions appear in your review queue without individual notifications.")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30 to "30 days", 90 to "90 days", 0 to "All time").forEach { (days, label) ->
                            androidx.compose.material3.FilterChip(selected = selectedDays == days,
                                onClick = { selectedDays = days }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    importOpen = false
                    if (smsAllowed) repository.importHistory(selectedDays)
                    else scope.launch { snackbar.showSnackbar("Allow SMS access in Bank setup first.") }
                }) { Text("Import SMS") }
            },
            dismissButton = { TextButton(onClick = { importOpen = false }) { Text("Cancel") } },
        )
    }
}
