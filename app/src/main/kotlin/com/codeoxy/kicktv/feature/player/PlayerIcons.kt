package com.codeoxy.kicktv.feature.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.unit.dp

/**
 * The player overlay's icons, drawn here rather than pulled from
 * material-icons-extended — that artifact ships thousands of vectors to
 * provide a handful, and 0004 removed it for exactly that reason. The fill
 * colour is a placeholder; Icon's tint decides what these end up as.
 */
private fun icon(name: String, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(build).build()

private fun ImageVector.Builder.filled(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    addPath(pathData = PathData(block), fill = SolidColor(Color.Black))

private fun ImageVector.Builder.outlined(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    addPath(
        pathData = PathData(block),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
    )

/** Speech bubble: chat on or off. */
val ChatBubbleIcon: ImageVector = icon("ChatBubble") {
    filled {
        moveTo(3f, 4f)
        lineTo(21f, 4f)
        lineTo(21f, 16f)
        lineTo(11f, 16f)
        lineTo(7f, 20f)
        lineTo(7f, 16f)
        lineTo(3f, 16f)
        close()
    }
}

/** Picture with the chat beside it — theatre mode. */
val LayoutTheatreIcon: ImageVector = icon("LayoutTheatre") {
    outlined {
        moveTo(2f, 5f)
        lineTo(22f, 5f)
        lineTo(22f, 19f)
        lineTo(2f, 19f)
        close()
    }
    filled {
        moveTo(16f, 6f)
        lineTo(21f, 6f)
        lineTo(21f, 18f)
        lineTo(16f, 18f)
        close()
    }
}

/** Picture with the chat floating on top of it — overlay mode. */
val LayoutOverlayIcon: ImageVector = icon("LayoutOverlay") {
    outlined {
        moveTo(2f, 5f)
        lineTo(22f, 5f)
        lineTo(22f, 19f)
        lineTo(2f, 19f)
        close()
    }
    filled {
        moveTo(13f, 11f)
        lineTo(20f, 11f)
        lineTo(20f, 17f)
        lineTo(13f, 17f)
        close()
    }
}

/** Clock: the sleep timer. A circle plus two hands, stroked like the layout icons. */
val SleepIcon: ImageVector = icon("Sleep") {
    outlined {
        moveTo(12f, 3f)
        curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
        curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
        curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
        curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f)
        close()
    }
    outlined {
        moveTo(12f, 12f)
        lineTo(12f, 7f)
    }
    outlined {
        moveTo(12f, 12f)
        lineTo(16f, 14.5f)
    }
}

/** Two sliders: the quality menu. */
val QualityIcon: ImageVector = icon("Quality") {
    filled {
        moveTo(3f, 8f)
        lineTo(21f, 8f)
        lineTo(21f, 10f)
        lineTo(3f, 10f)
        close()
    }
    filled {
        moveTo(7f, 5.5f)
        lineTo(10f, 5.5f)
        lineTo(10f, 12.5f)
        lineTo(7f, 12.5f)
        close()
    }
    filled {
        moveTo(3f, 15f)
        lineTo(21f, 15f)
        lineTo(21f, 17f)
        lineTo(3f, 17f)
        close()
    }
    filled {
        moveTo(14f, 12.5f)
        lineTo(17f, 12.5f)
        lineTo(17f, 19.5f)
        lineTo(14f, 19.5f)
        close()
    }
}

