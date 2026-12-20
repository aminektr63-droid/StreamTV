package com.amine.streamtv

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var overlay: TextView
    private lateinit var message: TextView
    private lateinit var http: DefaultHttpDataSource.Factory
    private val handler = Handler(Looper.getMainLooper())
    private var triedHls = false
    private var index = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        overlay = findViewById(R.id.overlay)
        message = findViewById(R.id.message)

        http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android TV) StreamTV")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000).setReadTimeoutMs(30000)
        player = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
        findViewById<PlayerView>(R.id.playerView).player = player

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> showMessage("Loading…")
                    else -> message.visibility = android.view.View.GONE
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (!triedHls) {
                    // Many IPTV links have no .m3u8 extension: retry explicitly as HLS
                    triedHls = true
                    val src = HlsMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(Repo.channels[index].url))
                    player.setMediaSource(src); player.prepare(); player.playWhenReady = true
                } else {
                    showMessage("Can't play this channel. Press Up/Down to try another.")
                }
            }
        })
        index = Repo.index.coerceIn(0, (Repo.channels.size - 1).coerceAtLeast(0))
        play()
    }

    private fun play() {
        if (Repo.channels.isEmpty()) { finish(); return }
        val ch = Repo.channels[index]
        triedHls = false
        player.setMediaItem(MediaItem.fromUri(ch.url))
        player.prepare()
        player.playWhenReady = true
        flash("${index + 1}. ${ch.name}")
    }

    private fun zap(step: Int) {
        if (Repo.channels.isEmpty()) return
        index = (index + step + Repo.channels.size) % Repo.channels.size
        play()
    }

    private fun flash(text: String) {
        overlay.text = text
        overlay.visibility = android.view.View.VISIBLE
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ overlay.visibility = android.view.View.GONE }, 3000)
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = android.view.View.VISIBLE
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    player.playWhenReady = !player.playWhenReady
                    flash(Repo.channels[index].name + if (player.playWhenReady) "" else "  (paused)")
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onStop() { super.onStop(); player.pause() }
    override fun onDestroy() { super.onDestroy(); handler.removeCallbacksAndMessages(null); player.release() }
}
