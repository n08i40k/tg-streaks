package ru.n08i40k.streaks.ui.upgrade

import ru.n08i40k.streaks.ui.upgrade.Easing.smooth
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random
import ru.n08i40k.streaks.ui.upgrade.UpgradeTimeline as T

internal object StreakUpgradeSound {
    const val SAMPLE_RATE = 44_100

    private const val SCAN_STEP = .001f
    private const val MIN_TICK_INTERVAL = .035f
    private const val WEAKEST_TICK = .1f
    private const val SHEEN_TICK = .35f

    private val ECHOES = listOf(.07f to .75f, .13f to .51f, .19f to .31f, .25f to .16f)

    fun render(fromDays: Int, toDays: Int, duration: Float): ShortArray {
        val mix = FloatArray((duration * SAMPLE_RATE).toInt())
        val noise = Random(fromDays * 31 + toDays)

        var lastCount = T.countValue(fromDays, toDays, 0f)
        var lastTick = -MIN_TICK_INTERVAL
        var time = 0f

        while (time < T.SWAP) {
            val count = T.countValue(fromDays, toDays, time)

            if (count != lastCount && time - lastTick >= MIN_TICK_INTERVAL) {
                tick(mix, noise, time, smooth(T.OLD_CHARGE.at(time)))
                lastTick = time
            }

            lastCount = count
            time += SCAN_STEP
        }

        impact(mix, noise, T.SWAP)
        tick(mix, noise, T.SHEEN.start, SHEEN_TICK)

        return ShortArray(mix.size) {
            (tanh(mix[it] * 1.4f) / tanh(1.4f) * .9f * Short.MAX_VALUE)
                .toInt()
                .toShort()
        }
    }

    private fun tick(mix: FloatArray, noise: Random, at: Float, strength: Float) {
        val gain = WEAKEST_TICK + (.85f - WEAKEST_TICK) * strength

        knock(
            mix,
            noise,
            at,
            gain,
            pitch = 380f + 420f * strength,
            body = .016f,
            click = .0015f,
            length = .06f
        )
    }

    private fun impact(mix: FloatArray, noise: Random, at: Float) {
        thump(mix, noise, at, gain = 1f, from = 140f, to = 48f, body = .18f, length = .6f)

        for ((offset, gain) in ECHOES) {
            thump(
                mix,
                noise,
                at + offset,
                gain * .6f,
                from = 230f,
                to = 150f,
                body = .04f,
                length = .15f
            )
        }
    }

    private fun knock(
        mix: FloatArray, noise: Random, at: Float, gain: Float,
        pitch: Float, body: Float, click: Float, length: Float,
    ) = synth(mix, at, length) { t ->
        val tone =
            sin(2 * PI.toFloat() * pitch * t) + .4f * sin(2 * PI.toFloat() * pitch * 2.7f * t)

        gain * (tone * exp(-t / body) * .7f + (noise.nextFloat() * 2 - 1) * exp(-t / click) * .5f)
    }

    private fun thump(
        mix: FloatArray, noise: Random, at: Float, gain: Float,
        from: Float, to: Float, body: Float, length: Float,
    ) {
        var phase = 0f
        var filtered = 0f

        synth(mix, at, length) { t ->
            val frequency = to + (from - to) * exp(-t / .05f)

            phase += 2 * PI.toFloat() * frequency / SAMPLE_RATE
            filtered += (noise.nextFloat() * 2 - 1 - filtered) * .08f
            gain * (sin(phase) * exp(-t / body) + filtered * exp(-t / .025f) * 1.5f)
        }
    }

    private inline fun synth(
        mix: FloatArray,
        at: Float,
        length: Float,
        sample: (t: Float) -> Float
    ) {
        val start = (at * SAMPLE_RATE).toInt()
        val end = minOf(mix.size, start + (length * SAMPLE_RATE).toInt())

        for (i in start until end)
            mix[i] += sample((i - start) / SAMPLE_RATE.toFloat())
    }
}
