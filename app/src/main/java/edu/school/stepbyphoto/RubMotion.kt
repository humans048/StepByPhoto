package edu.school.stepbyphoto

import kotlin.math.abs
import kotlin.math.hypot

internal data class Palm(val x: Float, val y: Float, val wristX: Float, val wristY: Float) {
    val size get() = hypot(x - wristX, y - wristY)
    fun distance(other: Palm) = hypot(wristX - other.wristX, wristY - other.wristY)
}

internal class RubMotion {
    private data class Sample(val time: Long, val x: Float, val y: Float)
    private val samples = ArrayDeque<Sample>()
    private var previous: Pair<Palm, Palm>? = null

    fun reset() {
        samples.clear()
        previous = null
    }

    fun observe(a: Palm, b: Palm, scale: Float, now: Long): Boolean {
        if (samples.isNotEmpty() && now - samples.last().time > 900) reset()
        val last = previous
        val reversed = last != null && a.distance(last.second) + b.distance(last.first) <
            a.distance(last.first) + b.distance(last.second)
        val first = if (reversed) b else a
        val second = if (reversed) a else b
        previous = first to second
        while (samples.isNotEmpty() && now - samples.first().time > 3000) samples.removeFirst()
        samples.addLast(Sample(now, (first.x - second.x) / scale, (first.y - second.y) / scale))
        if (samples.size < 6 || now - samples.first().time < 650) return false
        return repeated { it.x } || repeated { it.y }
    }

    private fun repeated(axis: (Sample) -> Float): Boolean {
        var extreme = axis(samples.first())
        var direction = 0
        var reversals = 0
        for (sample in samples) {
            val point = axis(sample)
            val change = point - extreme
            if (abs(change) < .26f && change * direction <= 0f) continue
            val next = if (change > 0) 1 else -1
            if (direction != 0 && direction != next) reversals++
            if (reversals >= 2) return true
            extreme = point
            direction = next
        }
        return false
    }
}
