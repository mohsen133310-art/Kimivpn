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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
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
    modifier: Modifier = Modifier
) {
    val configs by store.configs.collectAsState()
    val connection by VpnState.state.collectAsState()
    val selectedConfig = configs.find { it.id == selectedId }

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
                    .clickable(enabled = !connecting && (connected || selectedConfig != null)) {
                        if (connected) onDisconnect()
                        else selectedConfig?.let(onConnect)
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
                text = if (connected) "برای قطع اتصال لمس کنید" else "برای اتصال لمس کنید",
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

        Spacer(modifier = Modifier.weight(1f))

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
