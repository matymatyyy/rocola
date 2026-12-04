package com.maty.rocola.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maty.rocola.ui.components.LocalReduceMotion
import com.maty.rocola.ui.theme.Rocola
import com.maty.rocola.ui.theme.RocolaType
import kotlinx.coroutines.launch

/** Saltos que ofrecen las teclas que aparecen al mantener apretado anterior o siguiente. */
val SEEK_STEPS_SECONDS = intArrayOf(5, 10, 30)

/** Cuánto quedan a la vista esas teclas desde el último toque. */
const val SEEK_KEYS_VISIBLE_MS = 4_000L

private val stepsLabel = SEEK_STEPS_SECONDS.dropLast(1).joinToString(", ") + " o " + SEEK_STEPS_SECONDS.last()

enum class SeekDirection(val sign: Int, val symbol: String, val verb: String) {
    Back(-1, "−", "Retroceder"),
    Forward(1, "+", "Adelantar"),
}

/**
 * Tecla de anterior o siguiente: un toque cambia de tema y mantenerla apretada
 * despliega las teclas para saltar unos segundos dentro del tema.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SkipKey(
    icon: ImageVector,
    description: String,
    direction: SeekDirection,
    dimmed: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    onHold: () -> Unit,
    onSeek: (SeekDirection, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSeek by rememberUpdatedState(onSeek)
    // Con TalkBack los saltos también están en el menú de acciones de la tecla.
    val seekActions = remember(direction) {
        SEEK_STEPS_SECONDS.map { seconds ->
            CustomAccessibilityAction("${direction.verb} $seconds segundos") {
                currentOnSeek(direction, seconds)
                true
            }
        }
    }
    Box(
        modifier
            .size(56.dp)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClickLabel = "${direction.verb} $stepsLabel segundos",
                onLongClick = onHold,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                customActions = seekActions
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (dimmed) Rocola.Marfil.copy(alpha = 0.35f) else Rocola.Marfil,
            modifier = Modifier.size(36.dp),
        )
    }
}

/**
 * La tira de teclas de salto: −30 −10 −5 o +5 +10 +30, de menor a mayor en el sentido del tiempo.
 * Abajo corre una mecha que se consume mientras nadie la toca; cuando se apaga, la tira se esconde.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AnimatedVisibilityScope.SeekStrip(
    direction: SeekDirection,
    surface: Color,
    accent: Color,
    onAccent: Color,
    restartKey: Int,
    counting: Boolean,
    onTouch: () -> Unit,
    onSeek: (seconds: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val touch by rememberUpdatedState(onTouch)
    val shape = RoundedCornerShape(14.dp)
    val steps = if (direction == SeekDirection.Forward) SEEK_STEPS_SECONDS.toList() else SEEK_STEPS_SECONDS.reversed()
    // Se encienden una tras otra, de la más chica a la más grande. (Se arman acá afuera porque
    // dentro de la fila no se puede usar el alcance de AnimatedVisibility.)
    val keyEntrances: List<Modifier> = SEEK_STEPS_SECONDS.indices.map { order ->
        if (reduceMotion) {
            Modifier
        } else {
            Modifier.animateEnterExit(
                enter = fadeIn(tween(150, delayMillis = 45 * order)) +
                    slideInVertically(tween(320, delayMillis = 45 * order, easing = EaseOutBack)) { it / 2 },
                exit = ExitTransition.None,
            )
        }
    }
    Box(
        modifier
            .shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(surface)
            .border(1.dp, Rocola.Marfil.copy(alpha = 0.12f), shape)
            // Un toque entre las teclas no llega al dial de abajo: solo reinicia la cuenta.
            .pointerInput(Unit) { detectTapGestures { touch() } },
    ) {
        // Las teclas cubren toda la tira (cada una trae su propio margen), así todo toque cae en alguna.
        Row(Modifier.padding(horizontal = 2.dp)) {
            steps.forEach { seconds ->
                SeekKey(
                    seconds = seconds,
                    direction = direction,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = { onSeek(seconds) },
                    modifier = keyEntrances[SEEK_STEPS_SECONDS.indexOf(seconds)],
                )
            }
        }
        if (!reduceMotion) Fuse(restartKey, counting, accent, Modifier.matchParentSize())
    }
}

@Composable
private fun SeekKey(
    seconds: Int,
    direction: SeekDirection,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(stiffness = 700f), label = "seekKeyPress")
    // Al tocarla se ilumina con el color del disco y se apaga de a poco.
    val lit = if (pressed) 1f else flash.value
    val ink = lerp(Rocola.Marfil, onAccent, lit)
    val label = "${direction.verb} $seconds segundos"
    Box(
        modifier
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
                scope.launch {
                    flash.snapTo(1f)
                    flash.animateTo(0f, tween(420))
                }
            }
            .semantics { contentDescription = label }
            // Se toca en todo el alto de la tira; la tecla dibujada es más chica y abajo queda lugar para la mecha.
            .padding(start = 2.dp, end = 2.dp, top = 3.dp, bottom = 5.dp)
            .defaultMinSize(minWidth = 54.dp, minHeight = 34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(lerp(Rocola.Marfil.copy(alpha = 0.08f), accent, lit))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row {
            Text(
                direction.symbol + seconds,
                style = RocolaType.numeralLarge,
                color = ink,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                "s",
                style = RocolaType.numeral.copy(fontSize = 12.sp),
                color = ink.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 1.dp).alignByBaseline(),
            )
        }
    }
}

/** Línea finita al pie de la tira que se consume hacia el centro en [SEEK_KEYS_VISIBLE_MS]. */
@Composable
private fun Fuse(restartKey: Int, counting: Boolean, color: Color, modifier: Modifier) {
    val left = remember { Animatable(1f) }
    LaunchedEffect(restartKey, counting) {
        left.snapTo(1f)
        if (counting) left.animateTo(0f, tween(SEEK_KEYS_VISIBLE_MS.toInt(), easing = LinearEasing))
    }
    Box(
        modifier.drawBehind {
            val inset = 16.dp.toPx()
            val width = (size.width - inset * 2) * left.value
            if (width > 0f) {
                val y = size.height - 2.5.dp.toPx()
                drawLine(
                    color = color.copy(alpha = 0.8f),
                    start = Offset((size.width - width) / 2, y),
                    end = Offset((size.width + width) / 2, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}
