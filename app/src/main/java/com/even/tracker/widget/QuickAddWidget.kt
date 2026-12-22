package com.even.tracker.widget

import android.content.Context
import android.content.Intent
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.even.tracker.ui.voice.VoiceCaptureActivity

private val EvenWidgetColors = ColorProviders(
    light = lightColorScheme(
        primary = Color(0xFF163300),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF9FE870),
        onSecondary = Color(0xFF163300),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF122019),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF9FE870),
        onPrimary = Color(0xFF163300),
        secondary = Color(0xFF9FE870),
        onSecondary = Color(0xFF163300),
        surface = Color(0xFF161B18),
        onSurface = Color(0xFFEFF3EF),
    ),
)

class QuickAddWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme(colors = EvenWidgetColors) {
                WidgetContent(context)
            }
        }
    }

    @Composable
    private fun WidgetContent(context: Context) {
        val voiceIntent = Intent(context, VoiceCaptureActivity::class.java).apply {
            action = "com.even.tracker.ACTION_WIDGET_VOICE"
            putExtra(VoiceCaptureActivity.EXTRA_START_VOICE, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val keypadIntent = Intent(context, VoiceCaptureActivity::class.java).apply {
            action = "com.even.tracker.ACTION_WIDGET_KEYPAD"
            putExtra(VoiceCaptureActivity.EXTRA_START_VOICE, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(24.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Even",
                style = TextStyle(color = GlanceTheme.colors.onSurface),
            )
            Spacer(modifier = GlanceModifier.width(10.dp))
            Button(
                text = "Speak",
                onClick = actionStartActivity(voiceIntent),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Button(
                text = "+",
                onClick = actionStartActivity(keypadIntent),
            )
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}
