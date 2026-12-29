package net.gozar.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Redesigned PIX VPN home screen.
 *
 * This screen uses the existing ConfigStore and VpnState, and delegates
 * connection/disconnection to the app's existing VPN callbacks.
 */
@Composable
fun PixVpnHomeScreen(
    store: ConfigStore,
    selectedId: String?,
    onOpenPicker: () -> Unit,
    onConnect: (ProxyConfig) -> Unit,
    onDisconnect: () -> Unit,
    onCancelPick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val configs by store.configs.collectAsState()
    val connection by VpnState.state.collectAsState()
    val activeConfigId by VpnState.activeId.collectAsState()
    val error by VpnState.error.collectAsState()
    LaunchedEffect(activeConfigId, configs) {
        UsageStore.currentConfigKey = configs.find { it.id == activeConfigId }?.name
    }
    val picking by VpnState.picking.collectAsState()
    var totalUp by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var totalDown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var upSpeed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var downSpeed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        VpnBridge.counters.collect { counters ->
            totalUp = counters.totalUp
            totalDown = counters.totalDown
            upSpeed = counters.upSpeed
            downSpeed = counters.downSpeed
        }
    }

    LaunchedEffect(connection) {
        val off = connection != Connection.CONNECTED && connection != Connection.CONNECTING
        val rx = android.net.TrafficStats.getTotalRxBytes()
        if (rx == android.net.TrafficStats.UNSUPPORTED.toLong()) return@LaunchedEffect
        UsageStore.syncDirect(rx, android.net.TrafficStats.getTotalTxBytes(), off)
        if (!off) return@LaunchedEffect
        while (isActive) {
            delay(5000)
            UsageStore.syncDirect(
                android.net.TrafficStats.getTotalRxBytes(),
                android.net.TrafficStats.getTotalTxBytes(),
                true
            )
        }
    }

    val selectedConfig = configs.find { it.id == selectedId }
    var pingText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var pingBusy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var refreshBusy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var refreshText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }

    val connected = connection == Connection.CONNECTED
    val connecting = connection == Connection.CONNECTING
    val accent = Color(0xFF8B5CF6)
    val green = Color(0xFF22C55E)
    val statusColor by animateColorAsState(
        targetValue = if (connected) green else accent,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "pixVpnStatusColor"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFF8F6FF),
                        Color(0xFFF2EDFF),
                        Color(0xFFFFFFFF)
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PIX VPN",
                    color = Color(0xFF24163D),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "اتصال امن و ساده",
                    color = Color(0xFF786B8E),
                    fontSize = 12.sp
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE9E1F7))
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "PIX VPN",
                    tint = accent,
                    modifier = Modifier.padding(11.dp).size(23.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.88f))
                .border(1.dp, Color(0xFFEAE3F6), RoundedCornerShape(28.dp))
                .padding(vertical = 24.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = when {
                    connected -> "اتصال برقرار است"
                    picking -> "در حال انتخاب بهترین سرور..."
                    connecting -> "در حال اتصال..."
                    else -> "آماده اتصال"
                },
                color = Color(0xFF35264B),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    connected -> "ارتباط شما از طریق سرور انتخابی برقرار شده است"
                    picking -> "در حال بررسی سرورها؛ کمی صبر کنید"
                    connecting -> "لطفاً چند لحظه صبر کنید"
                    else -> "برای شروع، دکمه اتصال را بزنید"
                },
                color = Color(0xFF82758F),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 7.dp)
            )

            Box(
                modifier = Modifier
                    .padding(top = 25.dp, bottom = 17.dp)
                    .size(184.dp)
                    .shadow(22.dp, CircleShape, ambientColor = statusColor.copy(alpha = 0.25f))
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color.White, Color(0xFFF1EAFE), Color(0xFFE8DEFA))
                        )
                    )
                    .border(2.dp, statusColor.copy(alpha = 0.65f), CircleShape)
                    .clickable(enabled = picking || !connecting && (connected || selectedConfig != null)) {
                        when {
                            picking -> onCancelPick()
                            connected -> onDisconnect()
                            else -> selectedConfig?.let(onConnect)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(138.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF9B70F4), Color(0xFF7040CE))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = if (connected) "قطع اتصال" else "اتصال",
                        tint = Color.White,
                        modifier = Modifier.size(62.dp)
                    )
                }
            }

            Text(
                text = when { picking -> "برای لغو انتخاب لمس کنید"; connected -> "برای قطع اتصال لمس کنید"; else -> "برای اتصال لمس کنید" },
                color = Color(0xFF796A8C),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPicker),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE9E1F7)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 17.dp, vertical = 17.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF1EAFF)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.padding(11.dp).size(24.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 13.dp)
                ) {
                    Text(
                        text = "سرور انتخابی",
                        color = Color(0xFF9588A3),
                        fontSize = 11.sp
                    )
                    Text(
                        text = selectedConfig?.name ?: "هنوز سروری انتخاب نشده",
                        color = Color(0xFF2D2040),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (selectedConfig == null) "برای انتخاب سرور لمس کنید" else "برای تغییر سرور لمس کنید",
                        color = Color(0xFF9A8FA6),
                        fontSize = 10.sp
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = "انتخاب سرور",
                    tint = accent,
                    modifier = Modifier.size(27.dp)
                )
            }
        }

        if (selectedConfig == null) {
            Text(
                text = "برای اتصال ابتدا یک سرور از فهرست انتخاب کنید.",
                color = Color(0xFF81758D),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE9E1F7))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(15.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("↓ دانلود", color = Color(0xFF81758D), fontSize = 11.sp)
                    Text(
                        "${pixFormatBytes(downSpeed)}/ثانیه",
                        color = Color(0xFF7040CE),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("کل: ${pixFormatBytes(totalDown)}", color = Color(0xFF9A8FA6), fontSize = 10.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("↑ آپلود", color = Color(0xFF81758D), fontSize = 11.sp)
                    Text(
                        "${pixFormatBytes(upSpeed)}/ثانیه",
                        color = Color(0xFF7040CE),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("کل: ${pixFormatBytes(totalUp)}", color = Color(0xFF9A8FA6), fontSize = 10.sp)
                }
            }
        }

        if (!error.isNullOrBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4F2)),
                border = BorderStroke(1.dp, Color(0xFFF3C7C1))
            ) {
                Text(
                    text = "خطای اتصال: ${error}",
                    color = Color(0xFFB42318),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(13.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val cfg = selectedConfig ?: return@OutlinedButton
                    if (!pingBusy) {
                        pingBusy = true
                        pingText = "در حال بررسی..."
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            val ms = runCatching { SingBoxProbe.measureDelay(cfg) }.getOrDefault(-1)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                pingText = if (ms >= 0) "پینگ: ${ms} ms" else "سرور پاسخ نداد"
                                pingBusy = false
                            }
                        }
                    }
                },
                enabled = selectedConfig != null && !pingBusy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7040CE))
            ) {
                Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(17.dp))
                Text(if (pingBusy) "در حال پینگ" else "زدن پینگ", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    if (!refreshBusy) {
                        refreshBusy = true
                        refreshText = "در حال به‌روزرسانی..."
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            var updated = 0
                            var failed = 0
                            for (sub in store.subscriptions.value.filter { it.url.isNotBlank() }) {
                                val result = runCatching { SubscriptionFetcher.fetchFull(sub.url) }
                                result.onSuccess { data ->
                                    store.upsertSubscription(
                                        sub.copy(lastUpdated = System.currentTimeMillis()),
                                        data.configs
                                    )
                                    updated += data.configs.size
                                }.onFailure { failed++ }
                            }
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                refreshText = "به‌روزرسانی: $updated کانفیگ؛ خطا: $failed"
                                refreshBusy = false
                            }
                        }
                    }
                },
                enabled = !refreshBusy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7040CE))
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                Text(if (refreshBusy) "در حال..." else "به‌روزرسانی", fontSize = 11.sp)
            }
        }
        if (pingText.isNotBlank() || refreshText.isNotBlank()) {
            Text(
                text = listOf(pingText, refreshText).filter { it.isNotBlank() }.joinToString("   •   "),
                color = Color(0xFF7040CE),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE9E1F7))
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("اطلاعات روند اتصال", color = Color(0xFF35264B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "وضعیت: " + when (connection) {
                        Connection.CONNECTED -> "متصل"
                        Connection.CONNECTING -> "در حال اتصال"
                        else -> "قطع"
                    },
                    color = Color(0xFF7040CE), fontSize = 11.sp
                )
                Text("سرور: ${selectedConfig?.name ?: "انتخاب نشده"}", color = Color(0xFF81758D), fontSize = 11.sp)
                Text("آدرس: ${selectedConfig?.address ?: "—"}", color = Color(0xFF81758D), fontSize = 10.sp)
                if (!error.isNullOrBlank()) {
                    Text("جزئیات خطا: $error", color = Color(0xFFB42318), fontSize = 10.sp)
                } else {
                    Text("جزئیات خطا: موردی گزارش نشده", color = Color(0xFF81758D), fontSize = 10.sp)
                }
            }
        }

        OutlinedButton(
            onClick = onOpenPicker,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7040CE)),
            border = BorderStroke(1.dp, Color(0xFFBDA5EA))
        ) {
            Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  مدیریت و انتخاب سرورها", fontWeight = FontWeight.SemiBold)
        }
    }
}


private fun pixFormatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024.0))
}
