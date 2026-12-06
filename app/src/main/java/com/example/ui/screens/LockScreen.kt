package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.AppLockManager
import com.example.security.BiometricAvailability

/**
 * Biometric + 4-digit PIN lock screen adapted to Cough-n-Noir. Vnutryanka edition
 * with obsidian/cyan Liquid Glass aesthetic and Vnutryanka seal watermark.
 */
@Composable
fun KochNoirLockScreen(
    isDefaultPin: Boolean,
    autoTriggerBiometric: Boolean,
    biometricAvailable: Boolean,
    biometricStatus: BiometricAvailability = if (biometricAvailable) BiometricAvailability.AVAILABLE else BiometricAvailability.UNAVAILABLE,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: ((String) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(autoTriggerBiometric, biometricAvailable) {
        if (autoTriggerBiometric && biometricAvailable) {
            onRequestBiometric { msg -> errorMsg = msg }
        }
    }

    fun appendDigit(digit: Char) {
        if (enteredPin.length >= AppLockManager.PIN_LENGTH) return
        errorMsg = null
        val updated = enteredPin + digit
        enteredPin = updated
        if (updated.length == AppLockManager.PIN_LENGTH) {
            val ok = onVerifyPin(updated)
            if (!ok) {
                errorMsg = "Неверный ПИН-код"
                enteredPin = ""
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xEB050811),
                        Color(0xDF091122),
                        Color(0xF204070E)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val minContentHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minContentHeight)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand Header matching reference layout
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0E1729),
                    border = BorderStroke(1.dp, Color(0x5522D3EE)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_vnutryanka_seal),
                        contentDescription = "Внутрянка WorkShop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Cough-n-Noir",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF1F5F9)
                    )
                    Text(
                        text = "Внутрянка  WorkShop",
                        fontSize = 12.sp,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFF7DD3FC)
                    )
                }
            }

            // Lock Emblem + Title + PIN hints
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC0F1B33),
                    border = BorderStroke(1.5.dp, Color(0x6622D3EE)),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Экран блокировки",
                            tint = Color(0xFF22D3EE),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "Cough-n-Noir защищён",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Подтвердите вход отпечатком пальца или введите 4-значный ПИН-код",
                    fontSize = 14.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                if (isDefaultPin) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xAA102036),
                        border = BorderStroke(1.dp, Color(0x4422D3EE))
                    ) {
                        Text(
                            text = "Стандартный ПИН-код: 1111",
                            fontSize = 13.sp,
                            color = Color(0xFFBAE6FD),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Central Vnutryanka Watermark Seal + 4 PIN Dots + 3x4 Liquid Glass Keypad
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_vnutryanka_seal),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color(0xFF38BDF8)),
                    modifier = Modifier
                        .size(310.dp)
                        .alpha(0.14f)
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 4 PIN Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("lock_pin_dots")
                    ) {
                        repeat(AppLockManager.PIN_LENGTH) { idx ->
                            val filled = idx < enteredPin.length
                            val dotColor by animateColorAsState(
                                targetValue = if (filled) Color(0xFF22D3EE) else Color(0x3316243D),
                                label = "pinDot"
                            )
                            val borderColor = if (filled) Color(0xFF67E8F9) else Color(0x77475569)
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(1.5.dp, borderColor, CircleShape)
                            )
                        }
                    }

                    // 3x4 Keypad
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        rows.forEach { rowDigits ->
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                rowDigits.forEach { d ->
                                    KeypadDigitButton(
                                        digit = d,
                                        onClick = { appendDigit(d[0]) }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                            // Biometric button (bottom-left)
                            KeypadIconButton(
                                tag = "pin_biometric_button",
                                contentDescription = "Биометрия",
                                tint = if (biometricAvailable) Color(0xFF22D3EE) else Color(0xFF64748B),
                                onClick = {
                                    errorMsg = null
                                    onRequestBiometric { msg -> errorMsg = msg }
                                },
                                icon = { tint ->
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "Биометрия",
                                        tint = tint,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            )

                            KeypadDigitButton(
                                digit = "0",
                                onClick = { appendDigit('0') }
                            )

                            // Backspace button (bottom-right)
                            KeypadIconButton(
                                tag = "pin_backspace_button",
                                contentDescription = "Стереть",
                                tint = Color(0xFFE2E8F0),
                                onClick = {
                                    errorMsg = null
                                    if (enteredPin.isNotEmpty()) {
                                        enteredPin = enteredPin.dropLast(1)
                                    }
                                },
                                icon = { tint ->
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Стереть",
                                        tint = tint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Biometric quick label + Vnutryanka footer pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .testTag("lock_biometric_action")
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            errorMsg = null
                            onRequestBiometric { msg -> errorMsg = msg }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = Color(0xFF22D3EE),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Использовать биометрию / отпечаток",
                        color = Color(0xFF38BDF8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (biometricStatus == BiometricAvailability.NONE_ENROLLED) {
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("lock_enroll_biometric_button")
                    ) {
                        Text(
                            text = "Настроить отпечаток в настройках Android",
                            color = Color(0xFF7DD3FC),
                            fontSize = 13.sp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0x990C1424),
                    border = BorderStroke(1.dp, Color(0x3338BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Идея и концепция: Ирвин Эрвестский",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = ".",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Внутрянка WorkShop est. 2026",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF22D3EE),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color(0xB80E1729),
        border = BorderStroke(1.dp, Color(0x3638BDF8)),
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("pin_key_$digit")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                fontSize = 25.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFF8FAFC)
            )
        }
    }
}

@Composable
private fun KeypadIconButton(
    tag: String,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color(0xB80E1729),
        border = BorderStroke(1.dp, Color(0x3638BDF8)),
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            icon(tint)
        }
    }
}
