package com.formeofficial.ciunas.core

/** The lines shown on a blocked app. The same ones as on iPhone. */
object ShieldMessages {
    private val anyTime = listOf(
        "Nothing new in there.",
        "It'll all still be there later.",
        "Get back to what you were just doing.",
        "That was a habit, not a decision.",
        "Look up for a minute.",
        "Stick the kettle on instead.",
        "Would you not go for a walk?",
        "Ah here. Again?",
        "Ah, come on now.",
    )

    /** Mixed in from 22:00 to 06:00 only. */
    private val night = listOf(
        "Go to sleep. It'll keep.",
        "Tomorrow you will be delighted.",
    )

    private var last: String? = null

    fun pool(hour: Int): List<String> = if (hour >= 22 || hour < 6) anyTime + night else anyTime

    /** One at random, never the same as the one before. */
    fun next(hour: Int): String = pool(hour).filter { it != last }.random().also { last = it }
}
