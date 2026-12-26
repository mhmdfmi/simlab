package com.example.ui.components.shared

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.localizedText

data class SimlabSpeedDialAction(
    val label: String,
    val icon: ImageVector,
    val accentColor: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun SimlabSpeedDialScrim(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }
}

@Composable
fun SimlabSpeedDialFabColumn(
    actions: List<SimlabSpeedDialAction>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    toggleTestTag: String,
    modifier: Modifier = Modifier,
    mainFab: (@Composable () -> Unit)? = null
) {
    if (actions.isEmpty() && mainFab == null) return

    BackHandler(enabled = expanded) {
        onExpandedChange(false)
    }

    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "speed_dial_icon_rotation"
    )
    val alignEndPadding = if (mainFab != null) 8.dp else 0.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (actions.isNotEmpty()) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(180)),
                exit = fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(140))
            ) {
                Column(
                    modifier = Modifier.padding(end = alignEndPadding),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    actions.forEach { action ->
                        val labelInteraction = remember { MutableInteractionSource() }
                        val actionFabInteraction = remember { MutableInteractionSource() }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, action.accentColor.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .simlabPressScale(labelInteraction, pressedScale = 0.96f)
                                    .clickable(
                                        interactionSource = labelInteraction,
                                        indication = LocalIndication.current,
                                        onClick = {
                                            onExpandedChange(false)
                                            action.onClick()
                                        }
                                    )
                            ) {
                                Text(
                                    text = action.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }

                            SmallFloatingActionButton(
                                onClick = {
                                    onExpandedChange(false)
                                    action.onClick()
                                },
                                interactionSource = actionFabInteraction,
                                containerColor = action.accentColor,
                                contentColor = Color.White,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .size(40.dp)
                                    .simlabPressScale(actionFabInteraction, pressedScale = 0.92f)
                                    .testTag(action.testTag)
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.label,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            val toggleInteraction = remember { MutableInteractionSource() }
            SmallFloatingActionButton(
                onClick = { onExpandedChange(!expanded) },
                interactionSource = toggleInteraction,
                containerColor = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (expanded) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .padding(end = alignEndPadding)
                    .size(40.dp)
                    .simlabPressScale(toggleInteraction, pressedScale = 0.92f)
                    .testTag(toggleTestTag)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = if (expanded) {
                        localizedText("Tutup Menu Aksi", "Close Quick Actions")
                    } else {
                        localizedText("Buka Menu Aksi Lainnya", "Open More Actions")
                    },
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(iconRotation)
                )
            }
        }

        mainFab?.invoke()
    }
}
