package com.munawar.tunnelku.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.munawar.tunnelku.data.TunnelEntity
import com.munawar.tunnelku.vpn.VpnStatus
import com.munawar.tunnelku.vpn.WgConf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: TunnelViewModel = viewModel()) {
    val ctx = LocalContext.current
    val ui by vm.ui.collectAsState()
    val status by vm.vpnStatus.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showPasteDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<TunnelEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<TunnelEntity?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFromUri(uri)
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vm.toggleConnect()
        } else {
            scope.launch { snackbarHostState.showSnackbar("Izin VPN ditolak") }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(ui.message) {
        val msg = ui.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.consumeMessage()
        }
    }

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } catch (_: Throwable) {
            }
        }
    }

    fun onConnectClick() {
        val current = status
        if (current is VpnStatus.Connected || current is VpnStatus.Connecting) {
            vm.toggleConnect()
            return
        }
        if (vm.currentTunnel == null) {
            vm.toggleConnect() // akan memunculkan pesan "Belum ada tunnel"
            return
        }
        askNotificationPermission()
        try {
            val prepareIntent = VpnService.prepare(ctx)
            if (prepareIntent == null) {
                vm.toggleConnect()
            } else {
                vpnPermissionLauncher.launch(prepareIntent)
            }
        } catch (t: Throwable) {
            scope.launch { snackbarHostState.showSnackbar("Tidak bisa meminta izin VPN: ${t.message ?: "-"}") }
        }
    }

    val activeTunnel = ui.tunnels.firstOrNull { it.isActive } ?: ui.tunnels.firstOrNull()
    val connectedName = (status as? VpnStatus.Connected)?.tunnelName

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("TunnelKu", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("VPN WireGuard", color = TextDim, fontSize = 12.sp)
                }
                IconButton(onClick = { openVpnSettings(ctx) }) {
                    Icon(Icons.Filled.Settings, contentDescription = "Pengaturan VPN sistem", tint = TextDim)
                }
            }

            Spacer(Modifier.height(12.dp))

            ActiveCard(
                tunnel = activeTunnel,
                status = status,
                onToggle = { onConnectClick() }
            )

            Spacer(Modifier.height(14.dp))

            OutlinedButton(
                onClick = { openVpnSettings(ctx) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDim)
            ) {
                Text("Pengaturan VPN sistem", fontSize = 13.sp)
            }

            Spacer(Modifier.height(22.dp))

            SectionTitle("TUNNEL SAYA (${ui.tunnels.size})")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        try {
                            filePicker.launch(arrayOf("*/*"))
                        } catch (t: Throwable) {
                            scope.launch { snackbarHostState.showSnackbar("File picker tidak tersedia") }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Impor File", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { showPasteDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Tempel Teks", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            if (ui.tunnels.isEmpty()) {
                EmptyState()
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ui.tunnels.forEach { tunnel ->
                        TunnelCard(
                            tunnel = tunnel,
                            isConnected = connectedName != null && connectedName == tunnel.name,
                            onSelect = { vm.setActive(tunnel.id) },
                            onRename = { renameTarget = tunnel },
                            onDelete = { deleteTarget = tunnel }
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showPasteDialog) {
        PasteDialog(
            onDismiss = { showPasteDialog = false },
            onImport = { text ->
                showPasteDialog = false
                vm.importFromText(text)
            }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            tunnel = target,
            onDismiss = { renameTarget = null },
            onSave = { name ->
                renameTarget = null
                vm.rename(target.id, name)
            }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDeleteDialog(
            tunnel = target,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                vm.delete(target)
            }
        )
    }
}

private fun openVpnSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = TextDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
    )
}

@Composable
private fun ActiveCard(tunnel: TunnelEntity?, status: VpnStatus, onToggle: () -> Unit) {
    val info = remember(tunnel?.id, tunnel?.configText) {
        tunnel?.let { WgConf.serverInfo(it.configText) }
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = tunnel?.name ?: "Belum ada tunnel",
                color = TextMain,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            InfoRow("EndPoint", info?.endpoint ?: "-")
            InfoRow("IP", info?.address ?: "-")
            Spacer(Modifier.height(18.dp))
            ConnectButton(status = status, onClick = onToggle)
            Spacer(Modifier.height(14.dp))
            StatusBlock(status = status)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text("$label: ", color = TextDim, fontSize = 12.sp)
        Text(value, color = TextMain, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ConnectButton(status: VpnStatus, onClick: () -> Unit) {
    val connected = status is VpnStatus.Connected
    val connecting = status is VpnStatus.Connecting
    val bg = when {
        connected -> Ok
        connecting -> Accent.copy(alpha = 0.55f)
        else -> Accent
    }
    val label = when {
        connected -> "Putuskan"
        connecting -> "Menyambung…"
        else -> "Sambungkan"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(124.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (connecting) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.PowerSettingsNew,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(52.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatusBlock(status: VpnStatus) {
    val label: String
    val color: Color
    when (status) {
        is VpnStatus.Disconnected -> {
            label = "Nonaktif"
            color = TextDim
        }
        is VpnStatus.Connecting -> {
            label = "Menyambung…"
            color = Accent
        }
        is VpnStatus.Connected -> {
            label = "Tersambung"
            color = Ok
        }
        is VpnStatus.Failed -> {
            label = "Gagal"
            color = Danger
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (status is VpnStatus.Failed) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = status.message,
                color = Danger,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
        if (status is VpnStatus.Connected) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem("RX", formatBytes(status.stats.rx))
                StatItem("TX", formatBytes(status.stats.tx))
                StatItem("Handshake", formatHandshake(status.stats.lastHandshake))
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TunnelCard(
    tunnel: TunnelEntity,
    isConnected: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val info = remember(tunnel.id, tunnel.configText) { WgConf.serverInfo(tunnel.configText) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = tunnel.name,
                        color = TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tunnel.isActive) {
                        Spacer(Modifier.size(8.dp))
                        ActiveChip()
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = info.endpoint,
                    color = TextDim,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isConnected) {
                    Spacer(Modifier.height(3.dp))
                    Text("Sedang tersambung", color = Ok, fontSize = 12.sp)
                } else if (!tunnel.isActive) {
                    Spacer(Modifier.height(3.dp))
                    Text("Ketuk untuk memilih", color = TextDim, fontSize = 12.sp)
                }
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = "Ganti nama", tint = TextDim)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = TextDim)
            }
        }
    }
}

@Composable
private fun ActiveChip() {
    Surface(
        color = Accent.copy(alpha = 0.18f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = "Aktif",
            color = Accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun EmptyState() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = Accent,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("Belum ada tunnel", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Impor file .conf WireGuard dari penyedia VPN kamu, atau tempel isi konfigurasinya. Semua data tersimpan di HP ini.",
                color = TextDim,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text("Tempel Konfigurasi", color = TextMain, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Tempel isi file .conf WireGuard (bagian [Interface] dan [Peer]).",
                    color = TextDim,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 220.dp),
                    placeholder = { Text("[Interface]\nPrivateKey = ...", color = TextDim, fontSize = 12.sp) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = TextMain
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Stroke,
                        cursorColor = Accent
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(text) }, enabled = text.isNotBlank()) {
                Text("Impor", color = Accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = TextDim) }
        }
    )
}

@Composable
private fun RenameDialog(tunnel: TunnelEntity, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(tunnel.id) { mutableStateOf(tunnel.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text("Ganti Nama Tunnel", color = TextMain, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontSize = 14.sp, color = TextMain),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = Stroke,
                    cursorColor = Accent
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text("Simpan", color = Accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = TextDim) }
        }
    )
}

@Composable
private fun ConfirmDeleteDialog(tunnel: TunnelEntity, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text("Hapus Tunnel?", color = TextMain, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Tunnel \"${tunnel.name}\" akan dihapus dari perangkat ini.",
                color = TextDim,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Hapus", color = Danger, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = TextDim) }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = -1
    while (value >= 1024.0 && idx < units.size - 1) {
        value /= 1024.0
        idx++
    }
    return String.format(Locale.US, "%.2f %s", value, units[idx])
}

private fun formatHandshake(ms: Long): String {
    if (ms <= 0L) return "-"
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 0L -> "baru saja"
        diff < 5_000L -> "baru saja"
        diff < 60_000L -> "${diff / 1000} dtk lalu"
        diff < 3_600_000L -> "${diff / 60_000} mnt lalu"
        else -> SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
    }
}
