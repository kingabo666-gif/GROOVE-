package com.groove.music

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button
import android.content.res.ColorStateList
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem

class MainActivity : Activity() {

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        player = ExoPlayer.Builder(this).build()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(20, 30, 20, 30)
            setBackgroundColor(Color.BLACK)
        }

        val title = TextView(this).apply {
            text = "GROOVE"
            textSize = 38f
            setTextColor(Color.RED)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "YOUR MUSIC. YOUR VIBE."
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val songs = listOf(
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3"
        )

        player?.setMediaItems(
            songs.map { MediaItem.fromUri(it) }
        )
        player?.prepare()

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun musicButton(label: String): Button {
            return Button(this).apply {
                text = label
                textSize = 12f
                setTextColor(Color.WHITE)
                backgroundTintList =
                    ColorStateList.valueOf(Color.RED)
            }
        }

        val previous = musicButton("PREV")
        val play = musicButton("PLAY")
        val next = musicButton("NEXT")

        previous.setOnClickListener {
            player?.seekToPreviousMediaItem()
        }

        play.setOnClickListener {
            if (player?.isPlaying == true) {
                player?.pause()
                play.text = "PLAY"
            } else {
                player?.play()
                play.text = "PAUSE"
            }
        }

        next.setOnClickListener {
            player?.seekToNextMediaItem()
        }

        controls.addView(previous)
        controls.addView(play)
        controls.addView(next)

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(controls)

        setContentView(layout)
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
