package com.example

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Battery-optimized clock ticker that aligns strictly to minute boundaries (:00 seconds)
 * instead of waking up every second.
 */
@Composable
fun rememberMinuteTimestamp(): Long {
    var minuteEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            minuteEpochMs = now
            val delayUntilNextMinute = (60_000L - (now % 60_000L)).coerceAtLeast(250L)
            delay(delayUntilNextMinute)
        }
    }
    return minuteEpochMs
}

@Composable
fun rememberTimeFormatted(pattern: String, timestampMs: Long = rememberMinuteTimestamp()): String {
    return remember(pattern, timestampMs / 60_000L) {
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
    }
}

@Composable
fun CozyFacePreview(alarmTime: String, forceDark: Boolean, timestampMs: Long = rememberMinuteTimestamp()) {
    val context = LocalContext.current
    val infiniteTransition = rememberInfiniteTransition(label = "FloatFace")
    val floatAnim by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "FloatAnim"
    )

    val timeText = rememberTimeFormatted("h:mm", timestampMs)
    val dateText = rememberTimeFormatted("EEEE\nd MMM", timestampMs)

    val bgGradient = if (forceDark) {
        Brush.linearGradient(listOf(Color(0xBF1C1A22), Color(0x990E0E12)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFE2EDFE), Color(0xFFC9DDFB)))
    }
    val textColor = if (forceDark) Color.White else Color(0xFF1D1B20)
    val descColor = if (forceDark) Color.White.copy(alpha = 0.75f) else Color(0xFF49454F)
    val borderCol = if (forceDark) Color(0x4DFFFFFF) else Color(0x33000000)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(bgGradient)
            .border(1.2.dp, borderCol, RoundedCornerShape(28.dp))
            .clickable {
                try {
                    context.startActivity(WidgetUtils.getClockIntent(context))
                } catch (_: Exception) {
                    Toast.makeText(context, "Opening clock app...", Toast.LENGTH_SHORT).show()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.55f)
                .padding(start = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.W500,
                    color = textColor,
                    fontSize = 68.sp,
                    letterSpacing = (-2).sp
                ),
                modifier = Modifier.offset(y = (-8).dp)
            )
            Text(
                text = dateText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = descColor,
                    lineHeight = 18.sp,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            if (alarmTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            color = if (forceDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Alarm",
                        tint = if (forceDark) Color(0xFFFFF9C4) else Color(0xFFFFA000),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = alarmTime,
                        color = if (forceDark) Color(0xFFFFF9C4) else Color(0xFFFFA000),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Image(
            painter = painterResource(id = R.drawable.ic_doodle_face_cozy),
            contentDescription = "Doodle Face Cozy",
            modifier = Modifier
                .size(138.dp)
                .offset(y = floatAnim.dp)
                .align(Alignment.BottomEnd)
        )
    }
}

@Composable
fun BlobMonsterPreview(alarmTime: String, forceDark: Boolean, timestampMs: Long = rememberMinuteTimestamp()) {
    val context = LocalContext.current
    val infiniteTransition = rememberInfiniteTransition(label = "ScaleMonster")
    val wiggleAnim by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "WiggleAnim"
    )

    val timeText = rememberTimeFormatted("h:mm", timestampMs)
    val dayText = rememberTimeFormatted("EEEE", timestampMs).uppercase()
    val dateText = rememberTimeFormatted("d MMM", timestampMs)

    val bgGradient = if (forceDark) {
        Brush.linearGradient(listOf(Color(0xBF1C1A22), Color(0x990E0E12)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFDE8E6), Color(0xFFFCD0CD)))
    }
    val textColor = if (forceDark) Color.White else Color(0xFF202124)
    val borderCol = if (forceDark) Color(0x4DFFFFFF) else Color(0x33000000)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(bgGradient)
            .border(1.2.dp, borderCol, RoundedCornerShape(28.dp))
            .clickable {
                try {
                    context.startActivity(WidgetUtils.getClockIntent(context))
                } catch (_: Exception) {
                    Toast.makeText(context, "Opening clock app...", Toast.LENGTH_SHORT).show()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.55f)
                .padding(start = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.W500,
                    color = textColor,
                    fontSize = 68.sp,
                    letterSpacing = (-2).sp
                ),
                modifier = Modifier.offset(y = (-8).dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (forceDark) Color.White else Color(0xFFD93025),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = dayText,
                        color = if (forceDark) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    )
                }
                Text(
                    text = dateText,
                    color = if (forceDark) Color.White.copy(alpha = 0.82f) else Color.DarkGray,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                )
            }
            if (alarmTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            color = if (forceDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Alarm",
                        tint = Color(0xFFD93025),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = alarmTime,
                        color = Color(0xFFD93025),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Image(
            painter = painterResource(id = R.drawable.ic_doodle_monster),
            contentDescription = "Doodle Blob Monster",
            modifier = Modifier
                .size(138.dp)
                .scale(wiggleAnim)
                .offset(x = (wiggleAnim * 2 - 2).dp)
                .align(Alignment.BottomEnd)
        )
    }
}

@Composable
fun DotMatrixTimeText(
    timeText: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    dotScale: Float = 1.0f
) {
    val density = LocalDensity.current
    val dotSize = with(density) { 5.dp.toPx() } * dotScale
    val dotSpacing = with(density) { 1.dp.toPx() } * dotScale * 1.5f
    val charWidth = 5f * dotSize + 4f * dotSpacing
    val charHeight = 7f * dotSize + 6f * dotSpacing
    val charSpacing = with(density) { 5.dp.toPx() } * dotScale

    Canvas(modifier = modifier) {
        val dotMatrices = DotMatrixDrawer.dotMatrices
        val totalWidth = timeText.length * charWidth + (timeText.length - 1) * charSpacing
        val startX = (size.width - totalWidth) / 2f
        val startY = (size.height - charHeight) / 2f

        timeText.forEachIndexed { charIndex, char ->
            val grid = dotMatrices[char] ?: dotMatrices[' ']!!
            val charX = startX + charIndex.toFloat() * (charWidth + charSpacing)

            for (r in 0 until 7) {
                for (c in 0 until 5) {
                    val dotX = charX + c.toFloat() * (dotSize + dotSpacing) + dotSize / 2f
                    val dotY = startY + r.toFloat() * (dotSize + dotSpacing) + dotSize / 2f
                    val isActive = grid[r][c]
                    drawCircle(
                        color = if (isActive) color else color.copy(alpha = 0.08f),
                        radius = dotSize / 2f,
                        center = Offset(dotX, dotY)
                    )
                }
            }
        }
    }
}

@Composable
fun NothingPixelPreview(alarmTime: String, forceDark: Boolean, timestampMs: Long = rememberMinuteTimestamp()) {
    val context = LocalContext.current
    val timeText = rememberTimeFormatted("h:mm", timestampMs)
    val dateText = rememberTimeFormatted("d MMM yyyy", timestampMs)

    val bgGradient = if (forceDark) {
        Brush.linearGradient(listOf(Color(0xFF0C0D0E), Color(0xFF15181B)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFF2F4F7), Color(0xFFE4E7EC)))
    }

    val textColor = if (forceDark) Color.White else Color(0xFF101828)
    val descColor = if (forceDark) Color(0xFF888888) else Color(0xFF667085)
    val borderCol = if (forceDark) Color(0x4DFFFFFF) else Color(0x33000000)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(bgGradient)
            .border(1.2.dp, borderCol, RoundedCornerShape(28.dp))
            .clickable {
                try {
                    context.startActivity(WidgetUtils.getClockIntent(context))
                } catch (_: Exception) {
                    Toast.makeText(context, "Opening clock app...", Toast.LENGTH_SHORT).show()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp, horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DotMatrixTimeText(
                timeText = timeText,
                color = textColor,
                dotScale = 1.9f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = dateText,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = descColor,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    fontSize = 12.sp
                ),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            if (alarmTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            color = Color(0x19FF2D55),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0x33FF2D55),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .align(Alignment.CenterHorizontally)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFFFF2D55))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = alarmTime,
                        color = Color(0xFFFF2D55),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidGlassPreview(alarmTime: String, forceDark: Boolean, timestampMs: Long = rememberMinuteTimestamp()) {
    val context = LocalContext.current
    val timeText = rememberTimeFormatted("h:mm", timestampMs).replace(":", " : ")
    val dateText = rememberTimeFormatted("EEEE, MMMM d", timestampMs)

    val dateColor = Color(0xCCFFFFFF)
    val alarmColor = Color(0xFFFFFFFF)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(32.dp))
            .drawBehind {
                val w = this.size.width
                val h = this.size.height

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF030114),
                            Color(0xFF060D4D)
                        )
                    )
                )

                val wavePath = Path().apply {
                    moveTo(0f, h * 0.95f)
                    cubicTo(
                        w * 0.35f, h * 0.65f,
                        w * 0.65f, h * 0.15f,
                        w, h * 0.22f
                    )
                    lineTo(w, 0f)
                    lineTo(0f, 0f)
                    close()
                }

                drawPath(
                    path = wavePath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF4C21CA),
                            Color(0xFF1637C4),
                            Color(0xFF0B91EA)
                        ),
                        start = Offset(0f, h),
                        end = Offset(w, 0f)
                    ),
                    alpha = 0.9f
                )

                val shadowWave = Path().apply {
                    moveTo(0f, h * 0.52f)
                    cubicTo(
                        w * 0.4f, h * 0.52f,
                        w * 0.62f, h * 0.88f,
                        w * 0.95f, h * 0.72f
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }

                drawPath(
                    path = shadowWave,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x000F2188),
                            Color(0xCC0F2188),
                            Color(0xFA040621)
                        )
                    )
                )

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x00FFFFFF),
                            Color(0xB3FFFFFF),
                            Color(0x00FFFFFF)
                        )
                    ),
                    start = Offset(0f, h * 0.95f),
                    end = Offset(w, h * 0.22f),
                    strokeWidth = 3f
                )
            }
            .clickable {
                try {
                    context.startActivity(WidgetUtils.getClockIntent(context))
                } catch (_: Exception) {
                    Toast.makeText(context, "Opening clock app...", Toast.LENGTH_SHORT).show()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp, horizontal = 16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.wrapContentSize()
            ) {
                Text(
                    text = timeText,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 82.sp,
                        letterSpacing = (-4).sp,
                        color = Color.Black.copy(alpha = 0.4f),
                        shadow = Shadow(
                            color = Color(0x7F0091FF),
                            offset = Offset(0f, 8f),
                            blurRadius = 18f
                        )
                    ),
                    modifier = Modifier.offset(y = 2.dp)
                )

                Text(
                    text = timeText,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 82.sp,
                        letterSpacing = (-4).sp,
                        color = Color(0x3B4682FF)
                    )
                )

                Text(
                    text = timeText,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 82.sp,
                        letterSpacing = (-4).sp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF2FFFFFF),
                                Color(0x36FFFFFF),
                                Color(0x1AFFFFFF),
                                Color(0x52FFFFFF),
                                Color(0x36FFFFFF),
                                Color(0xA9FFFFFF)
                            )
                        )
                    )
                )

                Text(
                    text = timeText,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 82.sp,
                        letterSpacing = (-4).sp,
                        color = Color(0x40FFFFFF),
                        drawStyle = Stroke(width = 1f)
                    ),
                    modifier = Modifier.offset(x = (-0.5).dp, y = (-0.5).dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = dateText,
                fontFamily = FontFamily.SansSerif,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = dateColor,
                    fontSize = 15.sp,
                    letterSpacing = 0.5.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.35f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                )
            )

            if (alarmTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            color = Color(0x24FFFFFF),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .border(
                            width = 0.8.dp,
                            color = Color(0x3DFFFFFF),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Alarm",
                        tint = alarmColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = alarmTime,
                        fontFamily = FontFamily.SansSerif,
                        color = alarmColor,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.1.sp
                        )
                    )
                }
            }
        }
    }
}
