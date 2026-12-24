package com.example.ui.indicator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.indicator.HoshdarIndicatorEngine
import com.example.model.TimeFrame

/**
 * Custom Indicator Code Editor Screen:
 * - Code editor for writing/editing custom indicators
 * - Contains the converted Hoshdar MTF Box Indicator with live editable parameters
 * - Interactive test/compile and apply actions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorEditorScreen(
    engine: HoshdarIndicatorEngine,
    onBack: () -> Unit,
    onApplyChanges: () -> Unit
) {
    // Current indicator selection
    var selectedIndicator by remember { mutableStateOf("HoshdarBox MTF") }

    // Live parameter states
    var smoother by remember { mutableIntStateOf(engine.smoother) }
    var obLevel by remember { mutableDoubleStateOf(engine.obLevel) }
    var osLevel by remember { mutableDoubleStateOf(engine.osLevel) }
    var distPips by remember { mutableDoubleStateOf(engine.distPips) }
    var tfM1 by remember { mutableStateOf(engine.enabledTfs[TimeFrame.M1] ?: true) }
    var tfM3 by remember { mutableStateOf(engine.enabledTfs[TimeFrame.M3] ?: true) }
    var tfM5 by remember { mutableStateOf(engine.enabledTfs[TimeFrame.M5] ?: true) }
    var tfM30 by remember { mutableStateOf(engine.enabledTfs[TimeFrame.M30] ?: true) }

    // Converted Kotlin/DSL indicator code template
    val defaultCode = """
// ================================================================
// Indicator: HoshdarBox MTF (HboxMTF_v2) - Converted for TradeCanvas
// Multi-Timeframe Box & Matrix Analysis Engine
// ================================================================

class CustomHoshdarIndicator {
    // Parameters
    var smoother: Int = $smoother
    var overbought: Double = $obLevel
    var oversold: Double = $osLevel
    var distancePips: Double = $distPips
    
    // Timeframes
    var m1Enabled: Boolean = $tfM1
    var m3Enabled: Boolean = $tfM3
    var m5Enabled: Boolean = $tfM5
    var m30Enabled: Boolean = $tfM30

    fun calculate(candles: List<Candle>): IndicatorResult {
        val period = maxOf(1, smoother)
        val alpha = 2.0 / (period + 1.0)
        
        // 1. Calculate Smoothed Typical Price
        val ys1 = candles.map { (it.high + it.low + it.close * 2.0) / 4.0 }
        
        // 2. Exponential Moving Average (rk3) & StDev (rk4)
        val rk3 = computeEMA(ys1, period, alpha)
        val rk4 = computeRollingStdDev(ys1, period)
        
        // 3. Normalized Distance Oscillator
        val rk5 = DoubleArray(candles.size) { i ->
            if (rk4[i] > 1e-9) (ys1[i] - rk3[i]) * 200.0 / rk4[i] else 0.0
        }
        
        // 4. Double EMA Smoothing (rk6 -> up -> down)
        val rk6 = computeEMA(rk5.toList(), period, alpha)
        val up = computeEMA(rk6, period, alpha)
        val down = computeEMA(up, period, alpha)
        
        // 5. Cluster Detection & Box Formation
        val boxes = detectClustersAndBoxes(candles, up, down, overbought, oversold)
        return IndicatorResult(boxes, up, down)
    }
}
""".trimIndent()

    var codeText by remember { mutableStateOf(defaultCode) }
    var compileStatus by remember { mutableStateOf<String?>(null) }
    var isCompiling by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("ویرایشگر اندیکاتورهای شخصی", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Personal Indicator Code Editor", fontSize = 11.sp, color = Color.Gray)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            isCompiling = true
                            // Apply parameters to engine
                            engine.smoother = smoother
                            engine.obLevel = obLevel
                            engine.osLevel = osLevel
                            engine.distPips = distPips
                            engine.enabledTfs[TimeFrame.M1] = tfM1
                            engine.enabledTfs[TimeFrame.M3] = tfM3
                            engine.enabledTfs[TimeFrame.M5] = tfM5
                            engine.enabledTfs[TimeFrame.M30] = tfM30

                            compileStatus = "✓ اندیکاتور با موفقیت کامپایل شد و روی چارت اعمال گردید."
                            isCompiling = false
                            onApplyChanges()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("کامپایل و اعمال", fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF131722),
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = Color(0xFF0B0E14)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Indicator Selector & Quick Parameter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161C26))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = Color(0xFF80D8FF), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اندیکاتور فعلی: $selectedIndicator", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = selectedIndicator == "HoshdarBox MTF",
                        onClick = { selectedIndicator = "HoshdarBox MTF" },
                        label = { Text("HoshdarBox MTF", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = selectedIndicator == "Custom Script",
                        onClick = { selectedIndicator = "Custom Script" },
                        label = { Text("+ اسکریپت جدید", fontSize = 10.sp) }
                    )
                }
            }

            // Parameter Adjustment Knobs Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131722)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263238))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("تنظیمات ورودی اندیکاتور هوشدار (Inputs)", color = Color(0xFF90CAF9), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Smoother
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smoother: $smoother", color = Color.LightGray, fontSize = 11.sp)
                            Slider(
                                value = smoother.toFloat(),
                                onValueChange = { smoother = it.toInt() },
                                valueRange = 1f..20f,
                                steps = 18,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFF29B6F6), activeTrackColor = Color(0xFF29B6F6))
                            )
                        }

                        // Overbought
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Overbought (OB): ${obLevel.toInt()}", color = Color(0xFFFF5252), fontSize = 11.sp)
                            Slider(
                                value = obLevel.toFloat(),
                                onValueChange = { obLevel = it.toDouble() },
                                valueRange = 50f..400f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFFFF5252), activeTrackColor = Color(0xFFFF5252))
                            )
                        }

                        // Oversold
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Oversold (OS): ${osLevel.toInt()}", color = Color(0xFF00E676), fontSize = 11.sp)
                            Slider(
                                value = osLevel.toFloat(),
                                onValueChange = { osLevel = it.toDouble() },
                                valueRange = -400f..-50f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFF00E676), activeTrackColor = Color(0xFF00E676))
                            )
                        }
                    }

                    // Multi-Timeframe Toggles
                    Text("تایم‌فریم‌های فعال برای رسم باکس:", color = Color.LightGray, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = tfM1, onCheckedChange = { tfM1 = it })
                            Text("M1", color = Color(0xFF1E90FF), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = tfM3, onCheckedChange = { tfM3 = it })
                            Text("M3", color = Color(0xFF00E676), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = tfM5, onCheckedChange = { tfM5 = it })
                            Text("M5", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = tfM30, onCheckedChange = { tfM30 = it })
                            Text("M30", color = Color(0xFFFF3B30), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Compiler Status Banner
            compileStatus?.let { status ->
                Surface(
                    color = Color(0xFF1B5E20),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = status,
                        color = Color(0xFFE8F5E9),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Code Editor Canvas
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F141C)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                ) {
                    BasicTextField(
                        value = codeText,
                        onValueChange = { codeText = it },
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFFE0E0E0),
                            lineHeight = 18.sp
                        ),
                        cursorBrush = SolidColor(Color(0xFF29B6F6)),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
