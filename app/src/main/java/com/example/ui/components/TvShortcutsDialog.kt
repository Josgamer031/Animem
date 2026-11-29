package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp

/**
 * Adds lightweight focus scale and subtle border ring on focusable items
 * with zero per-item recomposition or layout invalidation.
 */
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(16.dp),
    focusedScale: Float = 1.03f,
    primaryColor: Color = Color(0xFF8B5CF6),
    secondaryColor: Color = Color(0xFF00E5FF)
): Modifier = this.then(
    TvFocusHighlightElement(
        shape = shape,
        focusedScale = focusedScale,
        primaryColor = primaryColor,
        secondaryColor = secondaryColor
    )
)

private data class TvFocusHighlightElement(
    val shape: Shape,
    val focusedScale: Float,
    val primaryColor: Color,
    val secondaryColor: Color
) : ModifierNodeElement<TvFocusHighlightNode>() {
    override fun create() = TvFocusHighlightNode(shape, focusedScale, primaryColor, secondaryColor)

    override fun update(node: TvFocusHighlightNode) {
        node.shape = shape
        node.focusedScale = focusedScale
        node.primaryColor = primaryColor
        node.secondaryColor = secondaryColor
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tvFocusHighlight"
        properties["shape"] = shape
        properties["focusedScale"] = focusedScale
    }
}

private class TvFocusHighlightNode(
    var shape: Shape,
    var focusedScale: Float,
    var primaryColor: Color,
    var secondaryColor: Color
) : Modifier.Node(), FocusEventModifierNode, DrawModifierNode {
    private var isFocused = false

    override fun onFocusEvent(focusState: FocusState) {
        val nowFocused = focusState.isFocused
        if (isFocused != nowFocused) {
            isFocused = nowFocused
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        if (isFocused) {
            scale(scale = focusedScale, pivot = center) {
                this@draw.drawContent()
                val strokePx = 2.5.dp.toPx()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    brush = Brush.linearGradient(listOf(secondaryColor, primaryColor)),
                    style = Stroke(width = strokePx)
                )
            }
        } else {
            drawContent()
        }
    }
}
