package com.formeofficial.ciunas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.formeofficial.ciunas.MainActivity
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.ActivityStats
import com.formeofficial.ciunas.core.Alarms
import com.formeofficial.ciunas.core.StampCard
import com.formeofficial.ciunas.core.StampCards
import com.formeofficial.ciunas.core.StampCatalog
import com.formeofficial.ciunas.core.Store
import java.time.ZoneId

/** The Home screen widget: this month's stamp card. Tapping it opens Ciúnas. */
class StampWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)

    override fun onDisabled(context: Context) = Alarms.cancel(context, Alarms.NEW_DAY)

    companion object {
        /** Redraws it, if there is one on the Home screen. Safe to call at any time. */
        fun update(context: Context) {
            // Some phones have no widgets at all.
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, StampWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            manager.updateAppWidget(widget, draw(context))
        }

        fun draw(context: Context): RemoteViews {
            val now = System.currentTimeMillis()
            val store = Store(context)
            val block = store.block.at(now)
            val stats = ActivityStats(store.sessions, block.startedAt, now)
            val today = stats.today
            val card = StampCards.current(store.cards, today)
            val county = StampCatalog.get(context).county(card.month)
            val note = note(card, stats.blockedToday, StampCards.stampedToday(card, today))

            // A new day starts a new count, and maybe a new card.
            val midnight = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            Alarms.setLoose(context, Alarms.NEW_DAY, midnight)

            return RemoteViews(context.packageName, R.layout.stamp_widget).apply {
                setTextViewText(R.id.widget_title, if (county == null) "Stamps" else "$county stamps")
                setTextViewText(R.id.widget_count, "${card.stamps.size} of ${StampCards.SLOTS}")
                setImageViewBitmap(R.id.widget_stamps, stamps(context, card))
                setContentDescription(R.id.widget_stamps, "${card.stamps.size} of ${StampCards.SLOTS} stamps")
                setTextViewText(R.id.widget_note, note)
                setOnClickPendingIntent(
                    R.id.widget,
                    PendingIntent.getActivity(
                        context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                    ),
                )
            }
        }

        fun note(card: StampCard, blockedToday: Long, stampedToday: Boolean): String {
            val left = StampCards.DAILY_GOAL - blockedToday
            return when {
                card.isFull -> "Card full. Open Ciúnas for your code"
                stampedToday -> "Today's stamp is done"
                left > 0 -> "Today: ${(left + 59_999) / 60_000} min to your next stamp"
                else -> "Your stamp is ready. Tap to stamp it"
            }
        }

        /** Two rows of ten: the stamps so far, then numbered empty slots. */
        private fun stamps(context: Context, card: StampCard): Bitmap {
            val width = 64f
            val height = width * 196 / 160
            val gap = 7f
            val edge = 5f // Room for a stamp's tilt.
            val picture = Bitmap.createBitmap(
                (width * 10 + gap * 9 + edge * 2).toInt(), (height * 2 + 10 + edge * 2).toInt(),
                Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(picture)
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0x2C, 0x38, 0x32)
                style = Paint.Style.STROKE
                strokeWidth = 2f
                pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
            }
            val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0xA3, 0xB0, 0xA8)
                textSize = 19f
                textAlign = Paint.Align.CENTER
            }
            repeat(StampCards.SLOTS) { index ->
                val x = edge + index % 10 * (width + gap)
                val y = edge + index / 10 * (height + 10)
                val stamp = card.stamps.getOrNull(index)
                if (stamp == null) {
                    canvas.drawRect(x + 1, y + 1, x + width - 1, y + height - 1, line)
                    canvas.drawText("${index + 1}", x + width / 2, y + height / 2 + 7, number)
                } else {
                    val art = ContextCompat.getDrawable(context, StampCatalog.picture(context, stamp.art))
                        ?: return@repeat
                    canvas.save()
                    canvas.rotate(stamp.tilt, x + width / 2, y + height / 2)
                    canvas.translate(x, y)
                    art.setBounds(0, 0, width.toInt(), height.toInt())
                    art.draw(canvas)
                    canvas.restore()
                }
            }
            return picture
        }
    }
}
