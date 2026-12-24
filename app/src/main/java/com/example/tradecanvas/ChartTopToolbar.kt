package com.example.tradecanvas

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.model.ConnectionState
import com.example.model.SymbolInfo
import com.example.model.TimeFrame

/**
 * Horizontally scrollable top toolbar containing:
 * - Timeframes (M1, M3, M5, M30)
 * - Crosshair toggle (+)
 * - Hoshdar Indicator overlay toggle
 * - Lower Oscillator toggle
 * - Sliding Trading Panel toggle
 * - Code Editor button
 * - Multi-window layout toggle
 * - MT5 Connection status & setup
 * - Collapsible slide handle
 */
@Composable
fun ChartTopToolbar(
    selectedTimeFrame: TimeFrame,
    onTimeFrameSelected: (TimeFrame) -> Unit,
    currentSymbol: String,
    symbols: List<SymbolInfo>,
    onSymbolSelected: (String) -> Unit,
    chartState: ChartState,
    windowLayoutMode: Int,
    onWindowLayoutChanged: (Int) -> Unit,
    onOpenCodeEditor: () -> Unit,
    onOpenMt5Dialog: () -> Unit,
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    var symbolMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF131722))
    ) {
        // Collapsible Main Toolbar Content
        AnimatedVisibility(
            visible = !chartState.isTopBarCollapsed,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Symbol Selector dropdown chip
                Box {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFF1E2433),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2A3447)),
                        modifier = Modifier.clickable { symbolMenuExpanded = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = currentSymbol,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 13.sp
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Select Symbol",
                                tint = Color.LightGray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = symbolMenuExpanded,
                        onDismissRequest = { symbolMenuExpanded = false },
                        modifier = Modifier.background(Color(0xFF1E2433))
                    ) {
                        symbols.forEach { sym ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(sym.symbol, color = Color.White, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(16.dp))
                                        Text(sym.name, color = Color.Gray, fontSize = 11.sp)
                                    }
                                },
                                onClick = {
                                    onSymbolSelected(sym.symbol)
                                    symbolMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Vertical Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color(0xFF2A3447))
                )

                // 2. Multi-Timeframe Buttons (M1, M3, M5, M30)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeFrame.entries.forEach { tf ->
                        val isSelected = tf == selectedTimeFrame
                        val tfColor = when (tf) {
                            TimeFrame.M1 -> Color(0xFF1E90FF)
                            TimeFrame.M3 -> Color(0xFF00E676)
                            TimeFrame.M5 -> Color(0xFFFFD700)
                            TimeFrame.M30 -> Color(0xFFFF3B30)
                        }

                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isSelected) tfColor.copy(alpha = 0.25f) else Color(0xFF1A202C),
                            border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, tfColor) else null,
                            modifier = Modifier.clickable { onTimeFrameSelected(tf) }
                        ) {
                            Text(
                                text = tf.tag,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color.LightGray,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Vertical Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color(0xFF2A3447))
                )

                // 3. Crosshair Toggle Button (+)
                FilterChip(
                    selected = chartState.crosshairEnabled,
                    onClick = { chartState.crosshairEnabled = !chartState.crosshairEnabled },
                    label = { Text("کرسر ✛", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF2196F3).copy(alpha = 0.3f),
                        selectedLabelColor = Color.White,
                        containerColor = Color(0xFF1A202C),
                        labelColor = Color.LightGray
                    )
                )

                // 4. Hoshdar MTF Boxes Indicator Toggle
                FilterChip(
                    selected = chartState.showHoshdarBoxes,
                    onClick = { chartState.showHoshdarBoxes = !chartState.showHoshdarBoxes },
                    label = { Text("باکس هوشدار", fontSize = 11.sp) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (chartState.showHoshdarBoxes) Color(0xFF00E676) else Color.Gray)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF00E676).copy(alpha = 0.2f),
                        selectedLabelColor = Color.White,
                        containerColor = Color(0xFF1A202C),
                        labelColor = Color.LightGray
                    )
                )

                // 5. Lower Oscillator Toggle
                FilterChip(
                    selected = !chartState.isOscillatorCollapsed,
                    onClick = { chartState.isOscillatorCollapsed = !chartState.isOscillatorCollapsed },
                    label = { Text("اوسیلاتور ماتریکس", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFFF9800).copy(alpha = 0.25f),
                        selectedLabelColor = Color.White,
                        containerColor = Color(0xFF1A202C),
                        labelColor = Color.LightGray
                    )
                )

                // 6. Sliding Trading Panel Toggle Button
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (chartState.isTradingPanelOpen) Color(0xFF4CAF50) else Color(0xFF2E7D32),
                    modifier = Modifier.clickable { chartState.isTradingPanelOpen = !chartState.isTradingPanelOpen }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = "Trading Panel", tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("معاملات", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // 7. Multi-Window Layout Selector
                Row(
                    modifier = Modifier
                        .background(Color(0xFF1E2433), RoundedCornerShape(4.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(1, 2, 4).forEach { layout ->
                        val isCur = windowLayoutMode == layout
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isCur) Color(0xFF29B6F6) else Color.Transparent)
                                .clickable { onWindowLayoutChanged(layout) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = when (layout) {
                                    1 -> "۱ چارت"
                                    2 -> "۲ چارت"
                                    else -> "۴ چارت"
                                },
                                color = if (isCur) Color.Black else Color.LightGray,
                                fontSize = 10.sp,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // 8. Custom Indicator Code Editor Button
                IconButton(
                    onClick = onOpenCodeEditor,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Code,
                        contentDescription = "Custom Indicator Code Editor",
                        tint = Color(0xFF80D8FF),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // 9. MT5 Expert Advisor Setup Button
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF263238),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF37474F)),
                    modifier = Modifier.clickable { onOpenMt5Dialog() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        val dotColor = when (connectionState) {
                            is ConnectionState.Connected -> Color(0xFF00E676)
                            is ConnectionState.Connecting -> Color(0xFFFFB300)
                            else -> Color(0xFFFF5252)
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("اتصال MT5", color = Color.White, fontSize = 10.sp)
                    }
                }
            }
        }

        // Sliding Collapse / Expand Handle Strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(Color(0xFF161C26))
                .clickable { chartState.isTopBarCollapsed = !chartState.isTopBarCollapsed },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (chartState.isTopBarCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = "Toggle Toolbar",
                    tint = Color.Gray,
                    modifier = Modifier.size(12.dp)
                )
                if (chartState.isTopBarCollapsed) {
                    Spacer(Modifier.width(4.dp))
                    Text("نوار ابزار (لمس برای باز شدن)", color = Color.Gray, fontSize = 9.sp)
                }
            }
        }
    }
}
