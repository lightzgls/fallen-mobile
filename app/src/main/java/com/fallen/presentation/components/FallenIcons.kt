package com.fallen.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.Warning

internal enum class AppIcon { Home, Decks, Search, Library, Back, Next, Down, Audio, Bookmark, Saved, Check, Close, More, Settings, User, Stats, Listen, Match, Play, Flip, Chat, History, Shuffle, Speed, Mail, Lock, Eye, EyeOff, Edit, Camera, LogOut, Trash, Bell, Send, Info, Warning, Refresh, Grid }

@Composable
internal fun FallenIcon(icon: AppIcon, modifier: Modifier = Modifier, description: String? = null, tint: Color = LocalContentColor.current) {
    Canvas(modifier.size(24.dp).then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })) {
        val u = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        val stroke = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(tint, point(x, y), point(x2, y2), 1.8f * u, StrokeCap.Round)
        fun path(vararg coordinates: Float) {
            val shape = Path().apply {
                moveTo(coordinates[0] * u, coordinates[1] * u)
                for (i in 2 until coordinates.size step 2) lineTo(coordinates[i] * u, coordinates[i + 1] * u)
            }
            drawPath(shape, tint, style = stroke)
        }
        fun box(x: Float, y: Float, w: Float, h: Float, radius: Float = 2f) =
            drawRoundRect(tint, point(x, y), Size(w * u, h * u), CornerRadius(radius * u), style = stroke)
        when (icon) {
            AppIcon.Mail -> { box(3f,5f,18f,14f); path(4f,7f,12f,13f,20f,7f) }
            AppIcon.Lock -> { box(5f,10f,14f,11f); path(8f,10f,8f,6f,10f,3f,14f,3f,16f,6f,16f,10f); line(12f,14f,12f,17f) }
            AppIcon.Edit -> { path(4f,20f,5f,15f,16f,4f,20f,8f,9f,19f,4f,20f); line(14f,6f,18f,10f) }
            AppIcon.Camera -> { path(3f,7f,8f,7f,10f,4f,14f,4f,16f,7f,21f,7f,21f,19f,3f,19f,3f,7f); drawCircle(tint,3f*u,point(12f,13f),style=stroke) }
            AppIcon.LogOut -> { path(10f,4f,4f,4f,4f,20f,10f,20f); line(9f,12f,21f,12f); path(17f,8f,21f,12f,17f,16f) }
            AppIcon.Trash -> { line(3f,6f,21f,6f); path(9f,6f,9f,3f,15f,3f,15f,6f); path(6f,6f,7f,21f,17f,21f,18f,6f); line(10f,10f,10f,17f); line(14f,10f,14f,17f) }
            AppIcon.Bell -> { path(4f,17f,6f,14f,6f,8f,8f,5f,12f,3f,16f,5f,18f,8f,18f,14f,20f,17f,4f,17f); path(10f,21f,14f,21f) }
            AppIcon.Eye, AppIcon.EyeOff -> {
                path(2f,12f,7f,7f,12f,5f,17f,7f,22f,12f,17f,17f,12f,19f,7f,17f,2f,12f)
                drawCircle(tint, 3f*u, point(12f,12f), style = stroke)
                if (icon == AppIcon.EyeOff) line(3f,3f,21f,21f)
            }
            AppIcon.Home -> { path(3f,10f,12f,3f,21f,10f); path(5f,9f,5f,21f,10f,21f,10f,14f,14f,14f,14f,21f,19f,21f,19f,9f) }
            AppIcon.Decks -> { box(4f,7f,13f,14f); path(8f,3f,20f,3f,20f,17f); line(8f,11f,13f,11f); line(8f,15f,13f,15f) }
            AppIcon.Search -> { drawCircle(tint, 7f*u, point(10.5f,10.5f), style=stroke); line(16f,16f,21f,21f) }
            AppIcon.Library -> { box(4f,4f,16f,17f); line(8f,8f,16f,8f); line(8f,12f,16f,12f); line(8f,16f,13f,16f) }
            AppIcon.Back -> { path(13f,5f,6f,12f,13f,19f); line(6f,12f,21f,12f) }
            AppIcon.Next -> { path(10f,5f,17f,12f,10f,19f) }
            AppIcon.Down -> { path(5f,9f,12f,16f,19f,9f) }
            AppIcon.Audio -> { path(4f,9f,8f,9f,13f,5f,13f,19f,8f,15f,4f,15f,4f,9f); drawArc(tint,-55f,110f,false,point(10f,5f),Size(11f*u,14f*u),style=stroke) }
            AppIcon.Bookmark, AppIcon.Saved -> {
                val mark = Path().apply { moveTo(6*u,3*u); lineTo(18*u,3*u); lineTo(18*u,21*u); lineTo(12*u,17*u); lineTo(6*u,21*u); close() }
                if (icon == AppIcon.Saved) drawPath(mark,tint) else drawPath(mark,tint,style=stroke)
            }
            AppIcon.Check -> path(5f,12f,10f,17f,20f,6f)
            AppIcon.Close -> { line(6f,6f,18f,18f); line(18f,6f,6f,18f) }
            AppIcon.More -> { listOf(5f,12f,19f).forEach { drawCircle(tint,1.5f*u,point(it,12f)) } }
            AppIcon.Settings -> { line(4f,6f,20f,6f); line(4f,12f,20f,12f); line(4f,18f,20f,18f); box(7f,4f,3f,4f,1f); box(14f,10f,3f,4f,1f); box(8f,16f,3f,4f,1f) }
            AppIcon.User -> { drawCircle(tint,3.5f*u,point(12f,7f),style=stroke); drawArc(tint,180f,180f,false,point(4f,13f),Size(16f*u,14f*u),style=stroke); line(4f,20f,20f,20f) }
            AppIcon.Stats -> { line(4f,21f,21f,21f); line(7f,16f,7f,11f); line(12f,16f,12f,5f); line(17f,16f,17f,8f) }
            AppIcon.Listen -> { drawArc(tint,180f,180f,false,point(4f,4f),Size(16f*u,18f*u),style=stroke); box(3f,12f,4f,8f); box(17f,12f,4f,8f) }
            AppIcon.Match -> { path(4f,7f,18f,7f,15f,4f); path(20f,17f,6f,17f,9f,20f) }
            AppIcon.Play -> path(8f,5f,19f,12f,8f,19f,8f,5f)
            AppIcon.Speed -> { drawArc(tint, 180f, 180f, false, point(3f,5f), Size(18f*u,18f*u), style=stroke); line(5f,17f,19f,17f); line(12f,15f,16f,10f); drawCircle(tint,1.3f*u,point(12f,15f)) }
            AppIcon.History -> { drawArc(tint, -75f, 280f, false, point(3f,3f), Size(18f*u,18f*u), style=stroke); path(3f,4f,3f,9f,8f,9f); path(12f,7f,12f,12f,16f,14f) }
            AppIcon.Shuffle -> { path(4f,6f,7f,6f,17f,18f,20f,18f); path(17f,15f,20f,18f,17f,21f); path(4f,18f,7f,18f,10f,14f); path(14f,9f,17f,6f,20f,6f); path(17f,3f,20f,6f,17f,9f) }
            AppIcon.Chat -> { box(3f, 4f, 18f, 14f, 3f); path(7f,18f,7f,21f,11f,18f); line(7f,9f,17f,9f); line(7f,13f,14f,13f) }
            AppIcon.Flip -> { path(5f,9f,5f,5f,9f,5f); path(5f,5f,18f,5f,20f,8f); path(19f,15f,19f,19f,15f,19f); path(19f,19f,6f,19f,4f,16f) }
            AppIcon.Send -> {
                path(3f, 10f, 21f, 3f, 14f, 21f, 10.5f, 13.5f, 3f, 10f)
                line(10.5f, 13.5f, 21f, 3f)
            }
            AppIcon.Info -> {
                drawCircle(tint, 9f * u, point(12f, 12f), style = stroke)
                drawCircle(tint, 1.1f * u, point(12f, 8f))
                line(12f, 11.5f, 12f, 16f)
            }
            AppIcon.Warning -> {
                path(12f, 3.5f, 21f, 19.5f, 3f, 19.5f, 12f, 3.5f)
                line(12f, 9.5f, 12f, 14f)
                drawCircle(tint, 1.1f * u, point(12f, 16.8f))
            }
            AppIcon.Refresh -> {
                drawArc(tint, 0f, 315f, false, point(4f, 4f), Size(16f * u, 16f * u), style = stroke)
                path(13f, 6f, 18f, 6f, 18f, 1.5f)
            }
            AppIcon.Grid -> {
                box(4f, 4f, 6.8f, 6.8f, 1.5f)
                box(13.2f, 4f, 6.8f, 6.8f, 1.5f)
                box(4f, 13.2f, 6.8f, 6.8f, 1.5f)
                box(13.2f, 13.2f, 6.8f, 6.8f, 1.5f)
            }
        }
    }
}
