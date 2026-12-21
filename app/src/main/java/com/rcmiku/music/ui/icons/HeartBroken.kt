package com.rcmiku.music.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Material-proportioned outlined broken heart icon matching [Favorite] / [FavoriteFill]
 * (960x960 viewport) used uniformly across all "dislike / not interested" controls.
 */
val HeartBroken: ImageVector
    get() {
        if (_HeartBroken != null) {
            return _HeartBroken!!
        }
        _HeartBroken = ImageVector.Builder(
            name = "HeartBroken",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 960f,
            viewportHeight = 960f
        ).apply {
            path(fill = SolidColor(Color(0xFF5F6368))) {
                moveTo(480f, 840f)
                lineToRelative(-58f, -52f)
                quadTo(321f, 697f, 255f, 631f)
                reflectiveQuadTo(150f, 512.5f)
                quadTo(111f, 460f, 95.5f, 416f)
                reflectiveQuadTo(80f, 326f)
                quadToRelative(0f, -94f, 63f, -157f)
                reflectiveQuadToRelative(157f, -63f)
                quadToRelative(52f, 0f, 99f, 22f)
                reflectiveQuadToRelative(81f, 62f)
                quadToRelative(34f, -40f, 81f, -62f)
                reflectiveQuadToRelative(99f, -22f)
                quadToRelative(94f, 0f, 157f, 63f)
                reflectiveQuadToRelative(63f, 157f)
                quadToRelative(0f, 46f, -15.5f, 90f)
                reflectiveQuadTo(810f, 512.5f)
                quadTo(771f, 565f, 705f, 631f)
                reflectiveQuadTo(538f, 788f)
                lineToRelative(-58f, 52f)
                close()
                moveTo(440f, 286f)
                quadToRelative(-28f, -44f, -65.5f, -72f)
                reflectiveQuadTo(300f, 186f)
                quadToRelative(-60f, 0f, -100f, 40f)
                reflectiveQuadToRelative(-40f, 100f)
                quadToRelative(0f, 35f, 14f, 70.5f)
                reflectiveQuadToRelative(50f, 81f)
                quadToRelative(36f, 45.5f, 98f, 107f)
                reflectiveQuadTo(458f, 712f)
                lineToRelative(22f, -104f)
                lineToRelative(-92f, -96f)
                lineToRelative(96f, -124f)
                lineToRelative(-44f, -102f)
                close()
                moveTo(520f, 286f)
                lineToRelative(42f, 114f)
                lineToRelative(-86f, 112f)
                lineToRelative(84f, 88f)
                lineToRelative(-28f, 106f)
                quadToRelative(78f, -72f, 131f, -128.5f)
                reflectiveQuadTo(736f, 477.5f)
                quadToRelative(36f, -45.5f, 50f, -81f)
                reflectiveQuadToRelative(14f, -70.5f)
                quadToRelative(0f, -60f, -40f, -100f)
                reflectiveQuadToRelative(-100f, -40f)
                quadToRelative(-38f, 0f, -74.5f, 28f)
                reflectiveQuadTo(520f, 286f)
                close()
            }
        }.build()

        return _HeartBroken!!
    }

@Suppress("ObjectPropertyName")
private var _HeartBroken: ImageVector? = null
