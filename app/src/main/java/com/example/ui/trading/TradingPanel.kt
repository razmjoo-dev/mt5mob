package com.example.ui.trading

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import kotlin.math.round

/**
 * Sliding trading panel that slides in/out over the chart.
 * Allows instant execution of BUY / SELL, Lot sizing, SL/TP management,
 * and live positions monitoring.
 */
@Composable
fun TradingPanel(
    isOpen: Boolean,
    onClose: () -> Unit,
    symbolInfo: SymbolInfo,
    accountInfo: AccountInfo,
    positions: List<Position>,
    onBuy: (lot: Double, sl: Double, tp: Double) -> Unit,
    onSell: (lot: Double, sl: Double, tp: Double) -> Unit,
    onClosePosition: (ticket: Long) -> Unit,
    onCloseAll: () -> Unit,
    onSetBreakEven: (ticket: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var lotSize by remember { mutableDoubleStateOf(0.10) }
    var slPips by remember { mutableDoubleStateOf(30.0) }
    var tpPips by remember { mutableDoubleStateOf(60.0) }
    var useSlTp by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = isOpen,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .width(320.dp)
                .fillMaxHeight(),
            color = Color(0xFF131722),
            shadowElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263238))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // Panel Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("پنل معاملاتی MT5", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                    }

                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close Panel", tint = Color.Gray, modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(color = Color(0xFF263238), modifier = Modifier.padding(vertical = 8.dp))

                // Account Mini Metrics
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A202C), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("موجودی (Balance)", color = Color.Gray, fontSize = 10.sp)
                        Text("$${"%.2f".format(accountInfo.balance)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Column {
                        Text("ارزش دارایی (Equity)", color = Color.Gray, fontSize = 10.sp)
                        val eqColor = if (accountInfo.equity >= accountInfo.balance) Color(0xFF00E676) else Color(0xFFFF5252)
                        Text("$${"%.2f".format(accountInfo.equity)}", color = eqColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Column {
                        Text("مارجین آزاد", color = Color.Gray, fontSize = 10.sp)
                        Text("$${"%.2f".format(accountInfo.freeMargin)}", color = Color.LightGray, fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Lot Size Stepper
                Text("حجم معامله (Lot):", color = Color.LightGray, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E2433), RoundedCornerShape(6.dp))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { lotSize = (lotSize - 0.10).coerceAtLeast(0.01) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("-0.1", color = Color.LightGray, fontSize = 10.sp)
                    }
                    IconButton(
                        onClick = { lotSize = (lotSize - 0.01).coerceAtLeast(0.01) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("-0.01", color = Color.LightGray, fontSize = 10.sp)
                    }

                    Text(
                        text = "%.2f".format(lotSize),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        fontSize = 16.sp
                    )

                    IconButton(
                        onClick = { lotSize = (lotSize + 0.01).coerceAtMost(50.0) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("+0.01", color = Color.LightGray, fontSize = 10.sp)
                    }
                    IconButton(
                        onClick = { lotSize = (lotSize + 0.10).coerceAtMost(50.0) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("+0.1", color = Color.LightGray, fontSize = 10.sp)
                    }
                }

                // Quick Lot Preset Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf(0.01, 0.05, 0.10, 0.50, 1.00).forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (lotSize == preset) Color(0xFF29B6F6).copy(alpha = 0.25f) else Color(0xFF1E2433),
                            border = if (lotSize == preset) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF29B6F6)) else null,
                            modifier = Modifier.clickable { lotSize = preset }
                        ) {
                            Text(
                                text = "%.2f".format(preset),
                                color = if (lotSize == preset) Color.White else Color.LightGray,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // SL / TP Checkbox toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = useSlTp,
                        onCheckedChange = { useSlTp = it },
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF29B6F6))
                    )
                    Text("تعیین حد سود (TP) و حد ضرر (SL)", color = Color.LightGray, fontSize = 11.sp)
                }

                if (useSlTp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("حد ضرر: ${slPips.toInt()} پیپ", color = Color(0xFFFF5252), fontSize = 10.sp)
                            Row {
                                IconButton(onClick = { slPips = (slPips - 10).coerceAtLeast(5.0) }, modifier = Modifier.size(28.dp)) {
                                    Text("-10", color = Color.Gray, fontSize = 9.sp)
                                }
                                IconButton(onClick = { slPips = (slPips + 10).coerceAtMost(500.0) }, modifier = Modifier.size(28.dp)) {
                                    Text("+10", color = Color.Gray, fontSize = 9.sp)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("حد سود: ${tpPips.toInt()} پیپ", color = Color(0xFF00E676), fontSize = 10.sp)
                            Row {
                                IconButton(onClick = { tpPips = (tpPips - 10).coerceAtLeast(5.0) }, modifier = Modifier.size(28.dp)) {
                                    Text("-10", color = Color.Gray, fontSize = 9.sp)
                                }
                                IconButton(onClick = { tpPips = (tpPips + 10).coerceAtMost(1000.0) }, modifier = Modifier.size(28.dp)) {
                                    Text("+10", color = Color.Gray, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Big One-Click SELL and BUY Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // SELL BUTTON
                    Button(
                        onClick = {
                            val sl = if (useSlTp) symbolInfo.bid + (slPips * symbolInfo.pipSize) else 0.0
                            val tp = if (useSlTp) symbolInfo.bid - (tpPips * symbolInfo.pipSize) else 0.0
                            onSell(lotSize, sl, tp)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("فروش (SELL)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                "%.${symbolInfo.digits}f".format(symbolInfo.bid),
                                fontSize = 11.sp,
                                color = Color(0xFFFFCDD2)
                            )
                        }
                    }

                    // BUY BUTTON
                    Button(
                        onClick = {
                            val sl = if (useSlTp) symbolInfo.ask - (slPips * symbolInfo.pipSize) else 0.0
                            val tp = if (useSlTp) symbolInfo.ask + (tpPips * symbolInfo.pipSize) else 0.0
                            onBuy(lotSize, sl, tp)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("خرید (BUY)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                "%.${symbolInfo.digits}f".format(symbolInfo.ask),
                                fontSize = 11.sp,
                                color = Color(0xFFC8E6C9)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFF263238), modifier = Modifier.padding(vertical = 10.dp))

                // Open Positions Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "معاملات باز (${positions.size})",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 12.sp
                    )

                    if (positions.isNotEmpty()) {
                        TextButton(
                            onClick = onCloseAll,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF5252))
                        ) {
                            Text("بستن همه", fontSize = 11.sp)
                        }
                    }
                }

                if (positions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("هیچ موقعیت بازی وجود ندارد", color = Color.Gray, fontSize = 11.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(positions, key = { it.ticket }) { pos ->
                            PositionCard(
                                position = pos,
                                digits = symbolInfo.digits,
                                onClose = { onClosePosition(pos.ticket) },
                                onBreakEven = { onSetBreakEven(pos.ticket) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PositionCard(
    position: Position,
    digits: Int,
    onClose: () -> Unit,
    onBreakEven: () -> Unit
) {
    val isBuy = position.type == OrderType.BUY
    val typeColor = if (isBuy) Color(0xFF00E676) else Color(0xFFFF5252)
    val profitColor = if (position.profit >= 0) Color(0xFF00E676) else Color(0xFFFF5252)

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF1E2433),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B3547)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Type Badge
                    Box(
                        modifier = Modifier
                            .background(typeColor.copy(alpha = 0.2f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(position.type.name, color = typeColor, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(position.symbol, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("${position.lot} lot", color = Color.LightGray, fontSize = 10.sp)
                }

                // Profit
                val sign = if (position.profit >= 0) "+" else ""
                Text(
                    text = "$sign$${"%.2f".format(position.profit)} (${"%.1f".format(position.pips)}p)",
                    color = profitColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${"%.${digits}f".format(position.openPrice)} ➜ ${"%.${digits}f".format(position.currentPrice)}",
                    color = Color.Gray,
                    fontSize = 10.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Breakeven action
                    OutlinedButton(
                        onClick = onBreakEven,
                        modifier = Modifier.height(26.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF80D8FF))
                    ) {
                        Text("BE", fontSize = 9.sp)
                    }

                    // Close action
                    Button(
                        onClick = onClose,
                        modifier = Modifier.height(26.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                    ) {
                        Text("بستن", fontSize = 9.sp)
                    }
                }
            }
        }
    }
}
