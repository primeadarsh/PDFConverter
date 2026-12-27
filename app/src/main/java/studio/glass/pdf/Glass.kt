package studio.glass.pdf

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val day = lightColorScheme(primary = Color(0xFF5147BA), secondary = Color(0xFF485788),
    background = Color(0xFFF0F1FC), surface = Color(0xFFF7F6FF), onSurface = Color(0xFF1A1D34),
    onSurfaceVariant = Color(0xFF4D526E), primaryContainer = Color(0xFFE1DFFF), onPrimaryContainer = Color(0xFF332980))
private val night = darkColorScheme(primary = Color(0xFFC6BCFF), secondary = Color(0xFFAFBEEC),
    background = Color(0xFF121524), surface = Color(0xFF212337), onSurface = Color(0xFFF1EFFF),
    onSurfaceVariant = Color(0xFFC2C4DB), primaryContainer = Color(0xFF393759), onPrimaryContainer = Color(0xFFEAE4FF))

@Composable fun StudioTheme(content: @Composable () -> Unit) {
    val palette = if (isSystemInDarkTheme()) night else day
    MaterialTheme(colorScheme = palette) {
        androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides palette.onSurface) { content() }
    }
}

@Composable fun Backdrop(content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val colors = if (dark) listOf(Color(0xFF172C48),Color(0xFF141727),Color(0xFF2D2148))
            else listOf(Color(0xFFCEE7FF),Color(0xFFF4F4FF),Color(0xFFDED7FF))
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(colors)), content = content)
    }
}

@Composable fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(26.dp)
    val fill = if (dark) listOf(Color(0xBF333B56), Color(0xAA24253C))
        else listOf(Color.White.copy(.86f), Color.White.copy(.50f))
    Column(modifier.clip(shape).background(Brush.linearGradient(fill))
        .border(1.dp, Color.White.copy(if (dark) .19f else .82f), shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable fun PrimaryAction(label: String, enabled: Boolean = true, click: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val gradient = if (enabled) listOf(Color(0xFF3758BA), Color(0xFF6750C1)) else
        listOf(Color(0xFF6D7184), Color(0xFF747587))
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(Brush.horizontalGradient(gradient))
        .border(1.dp,Color.White.copy(.32f),shape).clickable(enabled = enabled,
            role = androidx.compose.ui.semantics.Role.Button, onClick = click).padding(12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable fun PageIllustration() {
    Canvas(Modifier.fillMaxWidth().height(124.dp)) {
        val unit = size.height / 124f
        val w = 72 * unit
        val h = 91 * unit
        val origin = Offset(center.x - w/2, center.y - h/2)
        val round = CornerRadius(9*unit)
        rotate(-15f,center) {
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFA9DBFF), Color(0xFF6B9AE0))),
                origin - Offset(20*unit, 0f), Size(w,h),round)
        }
        rotate(13f,center) {
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFD4C3FF), Color(0xFF8170CC))),
                origin + Offset(20*unit, 0f), Size(w,h),round)
        }
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFFFF),Color(0xFFDCDDFB))),origin,Size(w,h),round)
        drawRoundRect(Color.White.copy(.85f),origin,Size(w,h),round,style=Stroke(unit))
        for (i in 0..2) {
            val start = origin + Offset(13*unit, (44+i*11)*unit)
            drawLine(Color(0xFF9595C8),start,start + Offset((if (i==2) 26 else 43)*unit,0f),3*unit)
        }
        drawCircle(Color(0xFF8285DD),6*unit,origin + Offset(19*unit,24*unit))
    }
}