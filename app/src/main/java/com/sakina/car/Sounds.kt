package com.sakina.car

import android.content.Context
import android.media.MediaPlayer

/** Plays the two bundled sounds (res/raw/safar_dua.mp3 and res/raw/bell_120.mp3). Never throws. */
object Sounds {
    private val players = HashMap<Int, MediaPlayer>()

    @Synchronized
    fun play(ctx: Context, resId: Int) {
        try {
            stop(resId)
            val mp = MediaPlayer.create(ctx.applicationContext, resId) ?: return
            mp.setOnCompletionListener { m ->
                try { m.release() } catch (_: Throwable) {}
                synchronized(this) { if (players[resId] === m) players.remove(resId) }
            }
            players[resId] = mp
            mp.start()
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    fun stop(resId: Int) {
        players.remove(resId)?.let { try { it.stop() } catch (_: Throwable) {}; try { it.release() } catch (_: Throwable) {} }
    }

    fun dua(ctx: Context) = play(ctx, R.raw.safar_dua)
    fun bell(ctx: Context) = play(ctx, R.raw.bell_120)
    fun saher(ctx: Context) = play(ctx, R.raw.saher_500)
    fun stopDua() = stop(R.raw.safar_dua)
}
