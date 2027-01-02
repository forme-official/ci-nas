package com.formeofficial.ciunas.core

import android.annotation.SuppressLint
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random

/** One stamp placed on a card. */
data class PlacedStamp(
    val day: LocalDate,
    /** Its name in stamps.json, such as "core-benbulben". */
    val art: String,
    /** A tilt of up to 7 degrees either way, so the card looks hand-stamped. */
    val tilt: Float,
    /** About half the stamps get a green postmark with the date. */
    val postmark: Boolean,
)

/** The card for one calendar month. */
data class StampCard(
    /** "2027-01" */
    val month: String,
    val stamps: List<PlacedStamp> = emptyList(),
    /** The discount code, picked once when the card is filled, then kept. */
    val code: String? = null,
) {
    val isFull: Boolean get() = stamps.size >= StampCards.SLOTS
}

/**
 * A stamp is earned for each day with at least 1 hour of blocking, one a day.
 * 20 in a calendar month fill the card, which gives a FORME discount code.
 * Worked out from the block times on this phone. Nothing is sent anywhere.
 */
object StampCards {
    const val SLOTS = 20
    const val DAILY_GOAL = 60 * 60 * 1000L

    fun monthOf(day: LocalDate): String = YearMonth.from(day).toString()

    /** "January" for "2027-01". */
    fun monthName(month: String): String =
        YearMonth.parse(month).month.getDisplayName(TextStyle.FULL, Locale.UK)

    /** This month's card, empty if nothing is stamped yet. */
    fun current(cards: List<StampCard>, today: LocalDate): StampCard =
        cards.find { it.month == monthOf(today) } ?: StampCard(monthOf(today))

    /** Earlier months' cards, newest first. */
    fun past(cards: List<StampCard>, today: LocalDate): List<StampCard> =
        cards.filter { it.month < monthOf(today) }.sortedByDescending { it.month }

    fun stampedToday(card: StampCard, today: LocalDate): Boolean = card.stamps.any { it.day == today }

    /** True when today has an hour blocked and no stamp yet. */
    fun canStamp(card: StampCard, blockedToday: Long, today: LocalDate): Boolean =
        blockedToday >= DAILY_GOAL && !card.isFull && !stampedToday(card, today)

    /** The cards with today's stamp placed. The picture is a surprise until now. */
    fun stamp(cards: List<StampCard>, catalog: StampCatalog, today: LocalDate): List<StampCard> {
        val card = current(cards, today)
        val order = catalog.order(card.month)
        val placed = card.stamps.map { it.art }.toSet()
        // The next one not on the card yet. Repeats only if the month runs out of pictures.
        val art = order.firstOrNull { it !in placed } ?: order[card.stamps.size % order.size]
        val tilt = Random.nextDouble(-7.0, 7.0).toFloat()
        var next = card.copy(stamps = card.stamps + PlacedStamp(today, art, tilt, Random.nextBoolean()))
        if (next.isFull && next.code == null) next = next.copy(code = catalog.codes[card.month]?.randomOrNull())
        // Two years of cards are kept.
        return (cards.filter { it.month != card.month } + next).sortedBy { it.month }.takeLast(24)
    }

    fun encode(cards: List<StampCard>): String = JSONArray(cards.map { card ->
        JSONObject().put("month", card.month).put("code", card.code).put("stamps", JSONArray(card.stamps.map {
            JSONObject().put("day", it.day.toString()).put("art", it.art)
                .put("tilt", it.tilt.toDouble()).put("postmark", it.postmark)
        }))
    }).toString()

    fun decode(text: String?): List<StampCard> = if (text == null) emptyList() else JSONArray(text).objects().map { card ->
        StampCard(
            month = card.getString("month"),
            stamps = card.getJSONArray("stamps").objects().map {
                PlacedStamp(
                    LocalDate.parse(it.getString("day")), it.getString("art"),
                    it.getDouble("tilt").toFloat(), it.getBoolean("postmark"),
                )
            },
            code = if (card.has("code")) card.getString("code") else null,
        )
    }
}

/** The stamp pictures, what they show, and the discount codes. The same files as the iPhone app. */
class StampCatalog(stampsText: String, codesText: String) {
    class About(val title: String, val place: String, val text: String)
    private class Month(val county: String?, val color: String, val stamps: List<String>)

    private val core: List<String>
    private val months: Map<Int, Month>
    val about: Map<String, About>
    val percent: Int
    val shopUrl: String
    val codes: Map<String, List<String>>

    init {
        val file = JSONObject(stampsText)
        core = file.getJSONArray("core").strings()
        val monthList = file.getJSONObject("months")
        months = monthList.keys().asSequence().associate { key ->
            val month = monthList.getJSONObject(key)
            key.toInt() to Month(
                if (month.has("county")) month.getString("county") else null,
                month.getString("color"), month.getJSONArray("stamps").strings(),
            )
        }
        val aboutList = file.getJSONObject("about")
        about = aboutList.keys().asSequence().associateWith { key ->
            val item = aboutList.getJSONObject(key)
            About(item.getString("title"), item.getString("place"), item.getString("text"))
        }
        percent = file.getJSONObject("reward").getInt("percent")
        shopUrl = file.getJSONObject("reward").getString("shopURL")
        val codeFile = JSONObject(codesText)
        codes = codeFile.keys().asSequence().filter { codeFile.get(it) is JSONArray }
            .associateWith { codeFile.getJSONArray(it).strings() }
    }

    /**
     * The month's own stamps first, then the core set, each shuffled. The same
     * month always gives the same order, so the next picture never changes.
     */
    fun order(month: String): List<String> {
        val random = Random(month.hashCode())
        return months[numberOf(month)]?.stamps.orEmpty().shuffled(random) + core.shuffled(random)
    }

    /** "Sligo" for "2027-01". */
    fun county(month: String): String? = months[numberOf(month)]?.county

    /** "#2D5A3D": tints the postmark. */
    fun color(month: String): String = months[numberOf(month)]?.color ?: "#2D5A3D"

    private fun numberOf(month: String) = month.substringAfter("-").toInt()

    companion object {
        private var loaded: StampCatalog? = null

        @Synchronized
        fun get(context: Context): StampCatalog = loaded ?: run {
            fun read(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
            StampCatalog(read("stamps.json"), read("reward-codes.json")).also { loaded = it }
        }

        /** The picture for a stamp, made by tools/make_stamps.py. Kept in the build by res/raw/keep.xml. */
        @SuppressLint("DiscouragedApi")
        fun picture(context: Context, art: String): Int = context.resources.getIdentifier(
            "stamp_" + art.replace("-", "_"), "drawable", "com.formeofficial.ciunas"
        )
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
