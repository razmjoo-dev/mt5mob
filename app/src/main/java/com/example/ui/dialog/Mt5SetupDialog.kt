package com.example.ui.dialog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.ConnectionMode
import com.example.model.ConnectionState
import com.example.service.Mql5BridgeCode
import com.example.service.Mt5BridgeClient

/**
 * Dialog to configure MT5 connection (Winlator / VPS / Simulator)
 * and copy the MQL5 Expert Advisor code.
 */
@Composable
fun Mt5SetupDialog(
    client: Mt5BridgeClient,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val connectionState by client.connectionState.collectAsState()
    val currentMode by client.connectionMode.collectAsState()
    val currentHost by client.host.collectAsState()
    val currentPort by client.port.collectAsState()
    val brokerUtcOffset by client.brokerUtcOffset.collectAsState()

    var selectedMode by remember { mutableStateOf(currentMode) }
    var hostInput by remember { mutableStateOf(currentHost) }
    var portInput by remember { mutableStateOf(currentPort.toString()) }
    var brokerOffsetInput by remember { mutableIntStateOf(brokerUtcOffset) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF131722),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2A3447)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lan, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تنظیمات اتصال متاتریدر ۵ (MT5)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                }

                Spacer(Modifier.height(12.dp))

                // Connection Mode Selector
                Text("نوع اتصال:", color = Color.LightGray, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConnectionMode.entries.forEach { mode ->
                        val isSel = selectedMode == mode
                        Button(
                            onClick = {
                                selectedMode = mode
                                if (mode == ConnectionMode.WINLATOR) {
                                    hostInput = "127.0.0.1"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) Color(0xFF29B6F6) else Color(0xFF1E2433)
                            ),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when (mode) {
                                    ConnectionMode.WINLATOR -> "وینلیتور"
                                    ConnectionMode.VPS -> "VPS سرور"
                                    ConnectionMode.SIMULATOR -> "شبیه‌ساز"
                                },
                                fontSize = 10.sp,
                                color = if (isSel) Color.Black else Color.LightGray,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Host and Port input
                if (selectedMode != ConnectionMode.SIMULATOR) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("آدرس IP یا دامنه (Host)", fontSize = 11.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF29B6F6),
                            unfocusedBorderColor = Color(0xFF37474F),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it },
                        label = { Text("پورت (Port)", fontSize = 11.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF29B6F6),
                            unfocusedBorderColor = Color(0xFF37474F),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Broker UTC offset slider (Iran Time calibration)
                Text(
                    "اختلاف ساعت بروکر با UTC (برای تبدیل دقیق به زمان ایران): UTC+$brokerOffsetInput",
                    color = Color(0xFF80D8FF),
                    fontSize = 11.sp
                )
                Slider(
                    value = brokerOffsetInput.toFloat(),
                    onValueChange = { brokerOffsetInput = it.toInt() },
                    valueRange = -5f..6f,
                    steps = 11,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF80D8FF), activeTrackColor = Color(0xFF80D8FF))
                )

                // Current Connection Status badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (connectionState) {
                        is ConnectionState.Connected -> Color(0xFF1B5E20)
                        is ConnectionState.Connecting -> Color(0xFFF57F17)
                        else -> Color(0xFFB71C1C)
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        val text = when (val s = connectionState) {
                            is ConnectionState.Connected -> "متصل به ${s.host} (پینگ: ${s.pingMs}ms)"
                            is ConnectionState.Connecting -> s.message
                            is ConnectionState.Error -> s.error
                            ConnectionState.Disconnected -> "قطع ارتباط"
                        }
                        Text(text, color = Color.White, fontSize = 11.sp)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Copy MQL5 EA Code Button
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("MQL5 EA", Mql5BridgeCode.SOURCE_CODE)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "کد اکسپرت با موفقیت کپی شد!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("کپی کد اکسپرت MT5 (TradeCanvasBridge.mq5)", fontSize = 11.sp, color = Color.White)
                }

                Spacer(Modifier.height(10.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("بستن", color = Color.LightGray, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 8080
                            client.setBrokerUtcOffset(brokerOffsetInput)
                            client.setConnectionConfig(selectedMode, hostInput, port)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("اتصال و ذخیره", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
