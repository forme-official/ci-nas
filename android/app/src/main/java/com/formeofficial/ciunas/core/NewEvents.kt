package com.formeofficial.ciunas.core

/** Picks out the events that were not there last time. */
class NewEvents {
    private var before = emptySet<String>()

    /** Takes everything read this time, oldest first, and returns what is new. */
    fun <T> of(events: List<T>, name: (T) -> String): List<T> {
        val names = events.map(name)
        val fresh = events.filterIndexed { i, _ -> names[i] !in before }
        before = names.toHashSet()
        return fresh
    }
}
