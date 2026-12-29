package net.gozar.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString

@Composable
fun PixConfigPreviewScreen(
    config: ProxyConfig,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val json = remember(config) {
        runCatching { SingBoxConfigBuilder.build(config) }
            .getOrElse { "{\\n  \\"error\\": \\"کانفیگ قابل ساخت نیست: ${it.message ?: "خطای نامشخص"}\\"\\n}" }
    }
    Column(
        modifier = modifier.fillMaxSize()
            .background(Color(0xFFF8F6FF))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE9E1F7))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("کانفیگ ساخته شد", color = Color(0xFF7040CE), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("نام: ${config.name}", color = Color(0xFF35264B), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("نوع: ${config.protocol.uppercase()}", color = Color(0xFF81758D), fontSize = 11.sp)
                Text("سرور: ${config.address}:${config.port}", color = Color(0xFF81758D), fontSize = 11.sp)
            }
        }
        Text("متن کانفیگ sing-box", color = Color(0xFF35264B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF211A30)),
            border = BorderStroke(1.dp, Color(0xFFBDA5EA))
        ) {
            SelectionContainer {
                Text(
                    json,
                    modifier = Modifier.fillMaxWidth().padding(13.dp),
                    color = Color(0xFFF1EAFF),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(json)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7040CE))
            ) { Text("کپی کانفیگ") }
            Button(
                onClick = onDone,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7040CE))
            ) { Text("بازگشت به برنامه") }
        }
    }
}
