package com.groove.music

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.content.ContentUris
import android.provider.MediaStore
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Canvas
import android.view.View
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.media.audiofx.Visualizer
import android.media.audiofx.Equalizer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

class MainActivity : Activity() {

    data class Song(
        val id: Long,
        val title: String,
        val artist: String,
        val albumId: Long
    )

    private lateinit var player: ExoPlayer
    private val songs = mutableListOf<Song>()
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var root: LinearLayout
    private lateinit var songList: LinearLayout
    private lateinit var cover: ImageView
    private lateinit var titleText: TextView
    private lateinit var artistText: TextView
    private lateinit var timeText: TextView
    private lateinit var seek: SeekBar
    private lateinit var playButton: Button
    private lateinit var visualView: MusicVisual

    private var visualizer: Visualizer? = null
    private var equalizer: Equalizer? = null
    private var visualSession = -1
    private var currentSong = 0
    private var seeking = false
    private var visualStyle = 0

    private val backgrounds = intArrayOf(
        Color.BLACK,
        Color.rgb(5, 10, 28),
        Color.rgb(24, 5, 35),
        Color.BLACK,
        Color.WHITE
    )

    private val accents = intArrayOf(
        Color.rgb(225, 0, 35),
        Color.rgb(30, 100, 255),
        Color.rgb(225, 0, 255),
        Color.rgb(212, 170, 45),
        Color.rgb(0, 150, 210)
    )

    private var skin = 0
    private val bg get() = backgrounds[skin]
    private val accent get() = accents[skin]
    private val fg get() =
        if (skin == 4) Color.BLACK else Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        skin = getPreferences(MODE_PRIVATE)
            .getInt("skin", 0).coerceIn(0, 4)

        player = ExoPlayer.Builder(this).build()
        player.repeatMode = Player.REPEAT_MODE_ALL

        buildInterface()
        requestMusicPermission()
        startProgress()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun text(
        value: String,
        size: Float,
        color: Int = fg
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
        }
    }

    private fun button(
        value: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = value
            textSize = 12f
            isAllCaps = false
            backgroundTintList =
                android.content.res.ColorStateList.valueOf(accent)
            setTextColor(Color.WHITE)
            setOnClickListener { action() }
        }
    }

    private fun buildInterface() {

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(12), dp(16), 0)
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)

        content.addView(text("GROOVE", 42f, accent))
        content.addView(text("YOUR MUSIC. YOUR VIBE.", 13f))

        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(android.R.drawable.ic_media_play)
        }

        val coverSize = minOf(
            resources.displayMetrics.widthPixels - dp(90),
            dp(330)
        )

        content.addView(
            cover,
            LinearLayout.LayoutParams(
                coverSize,
                coverSize
            ).apply {
                gravity = Gravity.CENTER
                topMargin = dp(20)
                bottomMargin = dp(12)
            }
        )

        titleText = text("Your Music", 25f)
        artistText = text("Groove", 15f)

        content.addView(titleText)
        content.addView(artistText)

        visualView = MusicVisual()

        content.addView(
            visualView,
            LinearLayout.LayoutParams(-1, dp(85))
        )

        seek = SeekBar(this)
        content.addView(seek)

        timeText = text("0:00 / 0:00", 13f)
        content.addView(timeText)

        seek.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onStartTrackingTouch(s: SeekBar?) {
                    seeking = true
                }

                override fun onStopTrackingTouch(s: SeekBar?) {
                    seeking = false
                    player.seekTo((s?.progress ?: 0).toLong())
                }

                override fun onProgressChanged(
                    s: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {}
            }
        )

        val controls = LinearLayout(this)

        controls.addView(button("⏮") {
            if (songs.isNotEmpty()) {
                currentSong =
                    (currentSong - 1 + songs.size) % songs.size
                playSong(currentSong)
            }
        }, LinearLayout.LayoutParams(0, dp(58), 1f))

        playButton = button("▶ PLAY") {
            if (player.isPlaying) {
                player.pause()
                playButton.text = "▶ PLAY"
            } else if (songs.isNotEmpty()) {
                if (player.mediaItemCount == 0) {
                    playSong(currentSong)
                } else {
                    player.play()
                    playButton.text = "❚❚ PAUSE"
                }
            }
        }

        controls.addView(
            playButton,
            LinearLayout.LayoutParams(0, dp(58), 1f)
        )

        controls.addView(button("⏭") {
            if (songs.isNotEmpty()) {
                currentSong = (currentSong + 1) % songs.size
                playSong(currentSong)
            }
        }, LinearLayout.LayoutParams(0, dp(58), 1f))

        content.addView(controls)

        val menu = LinearLayout(this)

        menu.addView(button("SKINS") {
            showSkins()
        }, LinearLayout.LayoutParams(0, dp(52), 1f))

        menu.addView(button("VISUAL") {
            visualStyle = (visualStyle + 1) % 3
            visualView.invalidate()
        }, LinearLayout.LayoutParams(0, dp(52), 1f))

        menu.addView(button("EQ") {
            showEqualizer()
        }, LinearLayout.LayoutParams(0, dp(52), 1f))

        content.addView(menu)

        val options = LinearLayout(this)

        options.addView(button("PLAY ALL") {
            if (songs.isNotEmpty()) playSong(0)
        }, LinearLayout.LayoutParams(0, dp(50), 1f))

        options.addView(button("SHUFFLE") {
            player.shuffleModeEnabled =
                !player.shuffleModeEnabled

            Toast.makeText(
                this,
                if (player.shuffleModeEnabled)
                    "Shuffle ON" else "Shuffle OFF",
                Toast.LENGTH_SHORT
            ).show()
        }, LinearLayout.LayoutParams(0, dp(50), 1f))

        options.addView(button("REPEAT") {
            player.repeatMode =
                if (player.repeatMode == Player.REPEAT_MODE_ONE)
                    Player.REPEAT_MODE_ALL
                else Player.REPEAT_MODE_ONE

            Toast.makeText(
                this,
                if (player.repeatMode == Player.REPEAT_MODE_ONE)
                    "Repeat one" else "Repeat all",
                Toast.LENGTH_SHORT
            ).show()
        }, LinearLayout.LayoutParams(0, dp(50), 1f))

        content.addView(options)

        content.addView(text("MY SONGS", 26f, accent))

        songList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        content.addView(songList)

        if (songs.isNotEmpty()) {
            displaySongs()
            updateSongInfo()
        }
    }

    private fun requestMusicPermission() {

        val permission =
            if (Build.VERSION.SDK_INT >= 33)
                Manifest.permission.READ_MEDIA_AUDIO
            else
                Manifest.permission.READ_EXTERNAL_STORAGE

        if (Build.VERSION.SDK_INT < 23 ||
            checkSelfPermission(permission) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            loadSongs()
        } else {
            requestPermissions(arrayOf(permission), 100)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == 100 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            loadSongs()
        }

        if (requestCode == 101 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            attachVisualizer()
        }
    }

    private fun loadSongs() {

        songs.clear()

        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID
        )

        try {
            contentResolver.query(
                uri,
                projection,
                null,
                null,
                MediaStore.Audio.Media.TITLE + " ASC"
            )?.use { cursor ->

                val idColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media._ID
                )

                val titleColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.TITLE
                )

                val artistColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ARTIST
                )

                val albumColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ALBUM_ID
                )

                while (cursor.moveToNext()) {
                    songs.add(
                        Song(
                            cursor.getLong(idColumn),
                            cursor.getString(titleColumn) ?: "Unknown song",
                            cursor.getString(artistColumn) ?: "Unknown artist",
                            cursor.getLong(albumColumn)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to read music storage",
                Toast.LENGTH_LONG
            ).show()
        }

        displaySongs()

        if (songs.isNotEmpty()) {
            currentSong = currentSong.coerceIn(0, songs.lastIndex)
            updateSongInfo()
        } else {
            titleText.text = "No songs found"
            artistText.text = "Add music to your phone"
        }
    }

    private fun displaySongs() {

        songList.removeAllViews()

        for (i in songs.indices) {
            val song = songs[i]

            val row = button(
                "▶  ${song.title}\n${song.artist}"
            ) {
                playSong(i)
            }

            row.gravity = Gravity.CENTER_VERTICAL
            row.textAlignment = View.TEXT_ALIGNMENT_VIEW_START

            songList.addView(
                row,
                LinearLayout.LayoutParams(-1, dp(68)).apply {
                    topMargin = dp(5)
                }
            )
        }
    }

    private fun playSong(index: Int) {

        if (index !in songs.indices) return

        currentSong = index

        val uri = ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            songs[index].id
        )

        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()

        updateSongInfo()
        playButton.text = "❚❚ PAUSE"

        handler.postDelayed({
            attachVisualizer()
        }, 800)
    }

    private fun updateSongInfo() {

        if (currentSong !in songs.indices) return

        val song = songs[currentSong]

        titleText.text = song.title
        artistText.text = song.artist

        val artUri = ContentUris.withAppendedId(
            android.net.Uri.parse(
                "content://media/external/audio/albumart"
            ),
            song.albumId
        )

        try {
            cover.setImageDrawable(null)
            cover.setImageURI(artUri)

            if (cover.drawable == null) {
                cover.setImageResource(
                    android.R.drawable.ic_media_play
                )
            }
        } catch (e: Exception) {
            cover.setImageResource(
                android.R.drawable.ic_media_play
            )
        }
    }

    private fun formatTime(ms: Long): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return "${seconds / 60}:%02d".format(seconds % 60)
    }

    private fun startProgress() {

        handler.post(object : Runnable {
            override fun run() {

                val duration = player.duration.coerceAtLeast(0)
                val position = player.currentPosition

                if (!seeking) {
                    seek.max = duration
                        .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

                    seek.progress = position.toInt()
                }

                timeText.text =
                    "${formatTime(position)} / ${formatTime(duration)}"

                if (player.isPlaying) {
                    playButton.text = "❚❚ PAUSE"

                    val session = player.audioSessionId

                    if (session > 0 && session != visualSession) {
                        attachVisualizer()
                    }
                }

                handler.postDelayed(this, 500)
            }
        })

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED &&
                    songs.isNotEmpty()
                ) {
                    if (player.repeatMode != Player.REPEAT_MODE_ONE) {
                        val next = if (player.shuffleModeEnabled) {
                            songs.indices.random()
                        } else {
                            (currentSong + 1) % songs.size
                        }

                        playSong(next)
                    }
                }
            }

            override fun onPlayerError(
                error: androidx.media3.common.PlaybackException
            ) {
                Toast.makeText(
                    this@MainActivity,
                    "Unable to play this audio file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
    }

    private fun attachVisualizer() {

        if (Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                101
            )
            return
        }

        val session = player.audioSessionId

        if (session <= 0 || session == visualSession) return

        try {
            visualizer?.release()
            equalizer?.release()

            visualizer = null
            equalizer = null

            visualSession = session

            equalizer = Equalizer(0, session).apply {
                enabled = true
            }

            visualizer = Visualizer(session).apply {
                captureSize =
                    Visualizer.getCaptureSizeRange()[0]

                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {

                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            waveform?.let {
                                runOnUiThread {
                                    visualView.wave = it.clone()
                                    visualView.invalidate()
                                }
                            }
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {}
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    true,
                    false
                )

                enabled = true
            }

        } catch (e: Exception) {
            visualSession = -1
        }
    }

    inner class MusicVisual : View(this@MainActivity) {

        var wave = ByteArray(128)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            paint.color = accent
            paint.strokeWidth = dp(3).toFloat()
            paint.style = Paint.Style.STROKE

            val w = width.toFloat()
            val h = height.toFloat()
            val middle = h / 2

            if (visualStyle == 2) {
                canvas.drawCircle(
                    w / 2,
                    middle,
                    h / 3,
                    paint
                )
                return
            }

            val count = 32
            val step = w / count

            for (i in 0 until count) {

                val sampleIndex =
                    i * wave.size / count

                val value =
                    if (sampleIndex < wave.size)
                        kotlin.math.abs(
                            wave[sampleIndex].toInt()
                        ) / 128f
                    else 0f

                val amplitude = dp(4) + value * h * 0.45f
                val x = step * i + step / 2

                if (visualStyle == 0) {
                    canvas.drawLine(
                        x,
                        middle - amplitude,
                        x,
                        middle + amplitude,
                        paint
                    )
                } else {
                    val nextX = x + step

                    canvas.drawLine(
                        x,
                        middle - amplitude,
                        nextX,
                        middle + amplitude,
                        paint
                    )
                }
            }
        }
    }

    private fun showSkins() {

        val names = arrayOf(
            "Groove Classic — Red",
            "Midnight — Blue",
            "Neon — Purple",
            "Gold Edition",
            "Ice — White and Blue"
        )

        android.app.AlertDialog.Builder(this)
            .setTitle("Choose your Groove skin")
            .setSingleChoiceItems(names, skin) { dialog, which ->

                skin = which

                getPreferences(MODE_PRIVATE)
                    .edit()
                    .putInt("skin", skin)
                    .apply()

                buildInterface()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEqualizer() {

        val eq = equalizer

        if (eq == null) {
            attachVisualizer()

            Toast.makeText(
                this,
                "Play a song and allow audio permission first",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(12))
        }

        val range = eq.bandLevelRange

        for (i in 0 until eq.numberOfBands.toInt()) {

            val band = i.toShort()

            val frequency =
                eq.getCenterFreq(band) / 1000

            layout.addView(
                TextView(this).apply {
                    text = "$frequency Hz"
                }
            )

            val slider = SeekBar(this).apply {
                max = (range[1] - range[0]).toInt()
                progress =
                    (eq.getBandLevel(band) - range[0]).toInt()
            }

            slider.setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {

                    override fun onProgressChanged(
                        s: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        if (fromUser) {
                            eq.setBandLevel(
                                band,
                                (progress + range[0]).toShort()
                            )
                        }
                    }

                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                }
            )

            layout.addView(slider)
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Groove Equalizer")
            .setView(layout)
            .setPositiveButton("Done", null)
            .setNeutralButton("Reset") { _, _ ->
                for (i in 0 until eq.numberOfBands.toInt()) {
                    eq.setBandLevel(i.toShort(), 0)
                }
            }
            .show()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        visualizer?.release()
        equalizer?.release()
        player.release()
        super.onDestroy()
    }
}
