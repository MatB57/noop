package com.noop.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.noop.R
import com.noop.ui.MainActivity
import java.text.DateFormat
import java.util.Date

/** Compact, glanceable companion to the daily-scores widget. */
class NoopLiveGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = runCatching { WidgetSnapshotStore.load(context) }.getOrDefault(WidgetSnapshot())
        val dark = runCatching {
            when (context.getSharedPreferences("noop_prefs", Context.MODE_PRIVATE)
                .getString("theme.appearance", "system")) {
                "light" -> false
                "dark" -> true
                else -> (context.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }.getOrDefault(true)
        provideContent { LiveWidgetContent(context, snapshot, dark) }
    }

    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        runCatching {
            android.appwidget.AppWidgetManager.getInstance(context).updateAppWidget(
                appWidgetId,
                android.widget.RemoteViews(context.packageName, R.layout.noop_widget_error),
            )
        }
    }
}

@Composable
private fun LiveWidgetContent(context: Context, snapshot: WidgetSnapshot, dark: Boolean) {
    val primary = ColorProvider(if (dark) Color(0xFFF4F6F8) else Color(0xFF1A2230))
    val secondary = ColorProvider(if (dark) Color(0xFF8A94A4) else Color(0xFF667080))
    Column(
        modifier = GlanceModifier.fillMaxSize().background(
            ColorProvider(if (dark) Color(0xFF0A1322) else Color(0xFFF4F1EA)),
        ).cornerRadius(16.dp).clickable(actionStartActivity<MainActivity>()).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(context.getString(R.string.widget_live_name), style = TextStyle(color = secondary, fontSize = 11.sp))
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    snapshot.heartRate?.let { context.getString(R.string.widget_live_hr, it) }
                        ?: context.getString(R.string.widget_live_hr_empty),
                    style = TextStyle(color = primary, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    snapshot.batteryPct?.let { context.getString(R.string.widget_live_battery, it) }
                        ?: context.getString(R.string.widget_live_battery_empty),
                    style = TextStyle(color = primary, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                )
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = when {
                        snapshot.connected -> context.getString(R.string.widget_live_connected)
                        snapshot.updatedAtMs > 0L -> DateFormat.getTimeInstance(DateFormat.SHORT)
                            .format(Date(snapshot.updatedAtMs))
                        else -> context.getString(R.string.widget_live_not_connected)
                    },
                    style = TextStyle(color = secondary, fontSize = 11.sp),
                )
            }
        }
    }
}
