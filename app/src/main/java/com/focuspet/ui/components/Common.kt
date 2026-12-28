package com.focuspet.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.focuspet.R
import com.focuspet.domain.PetArt
import com.focuspet.domain.PetVisual
import com.focuspet.ui.theme.LocalPalette
import kotlin.math.cos
import kotlin.math.sin

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

enum class BtnKind { PRIMARY, SECONDARY, DANGER }

enum class NavIconKind { CLOCK, BARS, CHAT, GEAR }

/** 通用卡片：圆角 / 边框 / 阴影全部来自主题 token。 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(p.cardRadius)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (p.cardShadow > 0.dp) Modifier.shadow(p.cardShadow, shape) else Modifier)
            .clip(shape)
            .background(p.cardBg)
            .border(1.dp, p.cardBorder, shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.PRIMARY,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    onPaper: Boolean = false,
    fontSize: Int = 15,
) {
    val p = LocalPalette.current
    val ink = if (onPaper) p.onPaper else p.text
    val inkMuted = if (onPaper) p.onPaperMuted else p.muted
    val inkLine = if (onPaper) p.onPaperLine else p.line
    val shape = RoundedCornerShape(p.btnRadius)
    val bg = when {
        !enabled -> p.accent.copy(alpha = 0.42f)
        kind == BtnKind.PRIMARY -> p.accent
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> inkMuted
        kind == BtnKind.PRIMARY -> p.accentText
        kind == BtnKind.DANGER -> p.dangerText
        else -> ink
    }
    val border = when (kind) {
        BtnKind.PRIMARY -> BorderStroke(1.dp, p.accent)
        BtnKind.DANGER -> BorderStroke(1.dp, p.dangerText)
        BtnKind.SECONDARY -> BorderStroke(1.dp, inkLine)
    }
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .border(border, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = fg,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AppTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null, fontSize: Int = 13) {
    val p = LocalPalette.current
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        color = color ?: p.text,
        fontSize = fontSize.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
    )
}

/** 自定义开关：四主题里保持统一形状（方 / 圆），不依赖 Material Switch。 */
@Composable
fun PetSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val p = LocalPalette.current
    val trackShape = RoundedCornerShape(if (p.square) 2.dp else 999.dp)
    val thumbShape = RoundedCornerShape(if (p.square) 1.dp else 999.dp)
    Box(
        modifier
            .size(46.dp, 26.dp)
            .clip(trackShape)
            .background(if (checked) p.accent else p.muted.copy(alpha = 0.34f))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(thumbShape)
                .background(if (checked) p.accentText else p.paper)
        )
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    maxLength: Int = 0,
    textSize: Int = 14,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    minHeight: Dp = 46.dp,
    textAlign: TextAlign = TextAlign.Start,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(p.inputRadius)
    BasicTextField(
        value = value,
        onValueChange = { v -> onValueChange(if (maxLength > 0) v.take(maxLength) else v) },
        enabled = enabled,
        singleLine = singleLine,
        textStyle = TextStyle(
            color = p.text,
            fontSize = textSize.sp,
            fontFamily = if (p.monoNumbers) FontFamily.Monospace else FontFamily.SansSerif,
            textAlign = textAlign,
        ),
        cursorBrush = SolidColor(p.accent),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onGo = { onImeAction?.invoke() },
            onSend = { onImeAction?.invoke() },
        ),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .clip(shape)
                    .background(p.inputBg)
                    .border(1.dp, p.line, shape)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        placeholder,
                        color = p.muted.copy(alpha = 0.82f),
                        fontSize = textSize.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
fun AppBadge(text: String, modifier: Modifier = Modifier, bg: Color? = null, fg: Color? = null) {
    val p = LocalPalette.current
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(if (p.square) 2.dp else 999.dp))
            .background(bg ?: p.chipBg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        color = fg ?: p.text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
        maxLines = 1,
    )
}

fun petArtRes(art: PetArt): Int = when (art) {
    PetArt.UNIFORM -> R.drawable.lizi_uniform
    PetArt.OUTDOOR -> R.drawable.lizi_outdoor
    PetArt.EVENING -> R.drawable.lizi_evening
    PetArt.PIXEL_UNIFORM -> R.drawable.lizi_pixel_uniform
    PetArt.PIXEL_OUTDOOR -> R.drawable.lizi_pixel_outdoor
    PetArt.PIXEL_EVENING -> R.drawable.lizi_pixel_evening
}

fun isPixelArt(art: PetArt): Boolean =
    art == PetArt.PIXEL_UNIFORM || art == PetArt.PIXEL_OUTDOOR || art == PetArt.PIXEL_EVENING

@Composable
fun PetImage(art: PetArt, modifier: Modifier = Modifier, height: Dp = 212.dp, bob: Boolean = true) {
    val inf = rememberInfiniteTransition(label = "pet-bob")
    val bobOffset by inf.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val res = petArtRes(art)
    // 像素栗子是 34×68 的小图：只给高度时 Image 会按固有宽度（34px）布局，显示成一个小点；
    // 这里按 1:2 宽高比补一个宽度（height/2），配合 FilterQuality.None 做最近邻放大。
    val mod = modifier
        .height(height)
        .then(if (isPixelArt(art)) Modifier.width(height * 0.5f) else Modifier)
        .graphicsLayer { if (bob) translationY = bobOffset.dp.toPx() }
    if (isPixelArt(art)) {
        // 像素栗子：用 Bitmap + FilterQuality.None 最近邻放大，保持像素颗粒
        val context = LocalContext.current
        val bitmap = remember(res) { BitmapFactory.decodeResource(context.resources, res)?.asImageBitmap() }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = mod,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
            )
        }
    } else {
        Image(
            painter = painterResource(res),
            contentDescription = null,
            modifier = mod,
            contentScale = ContentScale.Fit,
        )
    }
}

/** 桌宠展示区：苔藓主题有地台、液态玻璃有柔光、磁带未来用像素栗子。 */
@Composable
fun PetHero(visual: PetVisual, modifier: Modifier = Modifier, petHeight: Dp = 208.dp) {
    val p = LocalPalette.current
    Box(modifier.fillMaxWidth().height(petHeight + 20.dp), contentAlignment = Alignment.Center) {
        if (p.mossStage) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(petHeight * 0.56f)
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp)
            ) {
                val w = size.width
                val h = size.height
                drawOval(color = Color(0x225B7A55), topLeft = Offset(0f, h * 0.2f), size = Size(w, h * 0.8f))
                drawOval(
                    brush = Brush.verticalGradient(listOf(Color(0xFF7FA276), Color(0xFF547252))),
                    topLeft = Offset(w * 0.06f, h * 0.08f),
                    size = Size(w * 0.88f, h * 0.84f),
                )
                drawOval(color = Color(0x33556B45), topLeft = Offset(w * 0.1f, h * 0.76f), size = Size(w * 0.26f, h * 0.16f))
                drawOval(color = Color(0x33556B45), topLeft = Offset(w * 0.64f, h * 0.72f), size = Size(w * 0.24f, h * 0.15f))
            }
        }
        if (p.id == "glass") {
            Box(
                Modifier
                    .size(petHeight * 1.2f)
                    .background(Brush.radialGradient(listOf(Color(0xAAFFF1D0), Color(0x00FFF1D0))), CircleShape)
            )
        }
        if (p.id == "quiet") {
            Box(
                Modifier
                    .size(petHeight * 1.05f)
                    .background(Brush.radialGradient(listOf(Color(0x0F111111), Color(0x00111111))), CircleShape)
            )
        }
        PetImage(visual.art, height = petHeight, bob = true)
    }
}

@Composable
fun AppProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    color: Color? = null,
    track: Color? = null,
) {
    val p = LocalPalette.current
    val f = fraction.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(if (p.square) 0.dp else 999.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(track ?: p.line)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(f)
                .background(color ?: p.accent)
        )
    }
}

@Composable
fun NavIcon(kind: NavIconKind, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            NavIconKind.CLOCK -> {
                drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.56f), style = stroke)
                drawLine(tint, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.5f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.64f, h * 0.64f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), sw, StrokeCap.Round)
            }
            NavIconKind.BARS -> {
                val xs = listOf(0.2f, 0.4f, 0.6f, 0.8f)
                val tops = listOf(0.52f, 0.28f, 0.42f, 0.2f)
                xs.forEachIndexed { i, x ->
                    drawLine(tint, Offset(w * x, h * 0.86f), Offset(w * x, h * tops[i]), sw, StrokeCap.Round)
                }
            }
            NavIconKind.CHAT -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(w * 0.14f, h * 0.16f),
                    size = Size(w * 0.72f, h * 0.54f),
                    cornerRadius = CornerRadius(w * 0.14f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.3f, h * 0.7f), Offset(w * 0.24f, h * 0.86f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.24f, h * 0.86f), Offset(w * 0.46f, h * 0.72f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.38f), Offset(w * 0.68f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.52f), Offset(w * 0.56f, h * 0.52f), sw, StrokeCap.Round)
            }
            NavIconKind.GEAR -> {
                drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                val cx = w * 0.5f
                val cy = h * 0.5f
                for (i in 0 until 8) {
                    val a = Math.PI * 2 * i / 8
                    drawLine(
                        tint,
                        Offset(cx + cos(a).toFloat() * w * 0.26f, cy + sin(a).toFloat() * h * 0.26f),
                        Offset(cx + cos(a).toFloat() * w * 0.38f, cy + sin(a).toFloat() * h * 0.38f),
                        sw,
                        StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/** 统一弹层容器：moss 从底部弹出（像网页版底部卡片），其余居中；卡片用纸色（磁带主题是米色纸条）。 */
@Composable
fun AppDialog(onDismiss: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Dialog(
        onDismissRequest = { onDismiss?.invoke() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = onDismiss != null,
            dismissOnBackPress = onDismiss != null,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(p.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = onDismiss != null,
                ) { onDismiss?.invoke() },
            contentAlignment = if (p.id == "moss") Alignment.BottomCenter else Alignment.Center,
        ) {
            val shape = RoundedCornerShape(p.cardRadius)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .then(if (p.cardShadow > 0.dp) Modifier.shadow(p.cardShadow, shape) else Modifier)
                    .clip(shape)
                    .background(p.paper)
                    .border(1.dp, p.onPaperLine, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                content = content,
            )
        }
    }
}

@Composable
fun DialogTitle(text: String, modifier: Modifier = Modifier, size: Int = 26) {
    val p = LocalPalette.current
    Text(
        text,
        modifier = modifier,
        color = p.onPaper,
        fontFamily = p.headingFont,
        fontSize = size.sp,
        fontWeight = if (p.serifTitles) FontWeight.Normal else FontWeight.SemiBold,
        letterSpacing = if (p.serifTitles) 3.sp else 1.sp,
    )
}

@Composable
fun DialogBody(text: String, modifier: Modifier = Modifier, color: Color? = null, size: Int = 13, align: TextAlign = TextAlign.Start) {
    val p = LocalPalette.current
    Text(
        text,
        modifier = modifier,
        color = color ?: p.onPaperMuted,
        fontSize = size.sp,
        lineHeight = (size * 1.7).sp,
        textAlign = align,
    )
}

/** 顶部日期 + 等级小药丸（所有主页面共用）。 */
@Composable
fun TopHeader(dateLabel: String, level: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(dateLabel, color = p.muted, fontSize = 12.sp, letterSpacing = 0.5.sp)
        Box(Modifier.weight(1f))
        Row(
            Modifier
                .clip(RoundedCornerShape(if (p.square) 2.dp else 999.dp))
                .background(p.chipBg)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(p.accent, CircleShape)
            )
            Box(Modifier.width(5.dp))
            Text("Lv.$level", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = p.numFont)
        }
    }
}

/** 等宽数字倒计时文本。 */
@Composable
fun timerStyle(size: Int, color: Color? = null, bold: Boolean = false): TextStyle {
    val p = LocalPalette.current
    return TextStyle(
        color = color ?: p.text,
        fontSize = size.sp,
        fontFamily = p.numFont,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = if (p.monoNumbers) 1.sp else 0.sp,
    )
}
