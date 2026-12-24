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
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var player: ExoPlayer
    private lateinit var root: LinearLayout
    private lateinit var songList: LinearLayout
    private lateinit var artwork: ImageView
    private lateinit var songTitle: TextView
    private lateinit var artistTitle: TextView
    private lateinit var playButton: Button
    private lateinit var progress: SeekBar
    private lateinit var timeText: TextView
    private lateinit var visualizerLayout: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private val songs = mutableListOf<MediaItem>()
    private val covers = mutableListOf<Uri?>()

    private var equalizer: Equalizer? = null
    private var visualizer: Visualizer? = null
    private var dragging = false

    private val black = Color.BLACK
    private val dark = Color.rgb(22, 22, 22)
    private val red = Color.rgb(230, 20, 40)
    private val white = Color.WHITE
    private val gray = Color.LTGRAY

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun background(
        color: Int,
        radius: Int = 14
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun label(
        value: String,
        size: Float,
        color: Int = white
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
        }
    }

    private fun button(value: String): Button {
        return Button(this).apply {
            text = value
            textSize = 12f
            setTextColor(white)
            background = background(red)
        }
    }

    private fun vertical(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
    }

    private fun addSpace(height: Int) {
        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                1, dp(height)
            )
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        player = ExoPlayer.Builder(this).build()

        val scroll = ScrollView(this)
        root = vertical().apply {
            setPadding(dp(18), dp(24), dp(18), dp(24))
            setBackgroundColor(black)
        }

        scroll.addView(root)
        setContentView(scroll)

        val logo = label("GROOVE", 40f, red).apply {
            setTypeface(null, Typeface.BOLD)
        }

        root.addView(logo)
        root.addView(
            label("YOUR MUSIC. YOUR VIBE.", 13f, gray)
        )

        addSpace(20)

        artwork = ImageView(this).apply {
            setBackgroundColor(dark)
            setImageResource(
                android.R.drawable.ic_media_play
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
        }

        root.addView(
            artwork,
            LinearLayout.LayoutParams(dp(230), dp(230))
        )

        addSpace(12)

        songTitle = label("Select a song", 23f).apply {
            setTypeface(null, Typeface.BOLD)
        }

        artistTitle = label("Groove Music Player", 15f, gray)

        root.addView(songTitle)
        root.addView(artistTitle)

        addSpace(10)

        visualizerLayout = LinearLayout(this).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }

        for (i in 0 until 24) {
            val bar = View(this).apply {
                background = background(red, 3)
            }

            val params = LinearLayout.LayoutParams(
                dp(5), dp(5)
            ).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }

            visualizerLayout.addView(bar, params)
        }

        root.addView(
            visualizerLayout,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(65)
            )
        )

        progress = SeekBar(this).apply {
            max = 1000
        }

        root.addView(progress)

        timeText = label("0:00 / 0:00", 13f, gray)
        root.addView(timeText)

        progress.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    value: Int,
                    fromUser: Boolean
                ) {
                    if (fromUser && player.duration > 0) {
                        val position =
                            player.duration * value / 1000

                        timeText.text =
                            "${formatTime(position)} / " +
                            formatTime(player.duration)
                    }
                }

                override fun onStartTrackingTouch(
                    seekBar: SeekBar?
                ) {
                    dragging = true
                }

                override fun onStopTrackingTouch(
                    seekBar: SeekBar?
                ) {
                    val position =
                        player.duration * progress.progress / 1000

                    player.seekTo(position)
                    dragging = false
                }
            }
        )

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val previous = button("PREV")
        playButton = button("PLAY")
        val next = button("NEXT")

        controls.addView(previous)
        controls.addView(playButton)
        controls.addView(next)
        root.addView(controls)

        previous.setOnClickListener {
            player.seekToPreviousMediaItem()
        }

        playButton.setOnClickListener {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        }

        next.setOnClickListener {
            player.seekToNextMediaItem()
        }

        addSpace(15)

        val menu = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val musicButton = button("MY MUSIC")
        val onlineButton = button("ONLINE")
        val equalizerButton = button("EQ")

        menu.addView(musicButton)
        menu.addView(onlineButton)
        menu.addView(equalizerButton)

        root.addView(menu)

        musicButton.setOnClickListener {
            requestMusicAccess()
        }

        onlineButton.setOnClickListener {
            loadOnlineMusic()
        }

        equalizerButton.setOnClickListener {
            showEqualizer()
        }

        addSpace(20)

        root.addView(
            label("MY SONGS", 22f, red).apply {
                setTypeface(null, Typeface.BOLD)
            }
        )

        songList = vertical()
        root.addView(songList)

        player.addListener(object : Player.Listener {

            override fun onIsPlayingChanged(
                isPlaying: Boolean
            ) {
                playButton.text =
                    if (isPlaying) "PAUSE" else "PLAY"

                if (isPlaying) {
                    startVisualizer()
                } else {
                    stopVisualizer()
                }
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                val index = player.currentMediaItemIndex

                songTitle.text =
                    mediaItem?.mediaMetadata?.title
                        ?: "Select a song"

                artistTitle.text =
                    mediaItem?.mediaMetadata?.artist
                        ?: "Unknown artist"

                val cover =
                    if (index in covers.indices) {
                        covers[index]
                    } else {
                        null
                    }

                artwork.setImageURI(cover)

                if (artwork.drawable == null) {
                    artwork.setImageResource(
                        android.R.drawable.ic_media_play
                    )
                }

                if (player.isPlaying) {
                    startVisualizer()
                }
            }
        })

        updateProgress()
        requestMusicAccess()
    }

    private fun formatTime(ms: Long): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return "%d:%02d".format(
            seconds / 60,
            seconds % 60
        )
    }

    private fun updateProgress() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                val duration =
                    player.duration.coerceAtLeast(0)

                val position =
                    player.currentPosition.coerceAtLeast(0)

                if (!dragging && duration > 0) {
                    progress.progress =
                        (position * 1000 / duration).toInt()

                    timeText.text =
                        "${formatTime(position)} / " +
                        formatTime(duration)
                }

                handler.postDelayed(this, 500)
            }
        }, 500)
    }

    private fun requestMusicAccess() {
        val permission =
            if (Build.VERSION.SDK_INT >= 33) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

        if (checkSelfPermission(permission) ==
            PackageManager.PERMISSION_GRANTED) {
            loadDeviceMusic()
        } else {
            requestPermissions(
                arrayOf(permission), 101
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 101) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] ==
                PackageManager.PERMISSION_GRANTED) {
                loadDeviceMusic()
            } else {
                songTitle.text = "Allow music access"
            }
        }

        if (requestCode == 102 &&
            grantResults.isNotEmpty() &&
            grantResults[0] ==
            PackageManager.PERMISSION_GRANTED) {
            startVisualizer()
        }
    }

    private fun loadDeviceMusic() {
        songs.clear()
        covers.clear()

        val uri =
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID
        )

        try {
            contentResolver.query(
                uri,
                columns,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->

                val idColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media._ID
                )

                val titleColumn =
                    cursor.getColumnIndexOrThrow(
                        MediaStore.Audio.Media.TITLE
                    )

                val artistColumn =
                    cursor.getColumnIndexOrThrow(
                        MediaStore.Audio.Media.ARTIST
                    )

                val albumColumn =
                    cursor.getColumnIndexOrThrow(
                        MediaStore.Audio.Media.ALBUM_ID
                    )

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)

                    val title =
                        cursor.getString(titleColumn)
                            ?: "Unknown song"

                    val artist =
                        cursor.getString(artistColumn)
                            ?: "Unknown artist"

                    val albumId =
                        cursor.getLong(albumColumn)

                    val songUri =
                        ContentUris.withAppendedId(uri, id)

                    val albumUri =
                        ContentUris.withAppendedId(
                            Uri.parse(
                                "content://media/external/audio/albumart"
                            ),
                            albumId
                        )

                    covers.add(albumUri)

                    songs.add(
                        MediaItem.Builder()
                            .setUri(songUri)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(title)
                                    .setArtist(artist)
                                    .setArtworkUri(albumUri)
                                    .build()
                            )
                            .build()
                    )
                }
            }
        } catch (e: Exception) {
            songTitle.text = "Cannot load music"
        }

        showSongs()
    }

    private fun loadOnlineMusic() {
        songs.clear()
        covers.clear()

        for (i in 1..3) {
            covers.add(null)

            songs.add(
                MediaItem.Builder()
                    .setUri(
                        "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$i.mp3"
                    )
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Online Song $i")
                            .setArtist("SoundHelix")
                            .build()
                    )
                    .build()
            )
        }

        showSongs()
    }

    private fun showSongs() {
        songList.removeAllViews()

        player.setMediaItems(songs)

        if (songs.isEmpty()) {
            songTitle.text = "No songs found"
            return
        }

        player.prepare()

        songs.forEachIndexed { index, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = background(dark)
            }

            val image = ImageView(this).apply {
                setImageURI(covers[index])
                scaleType = ImageView.ScaleType.CENTER_CROP

                if (drawable == null) {
                    setImageResource(
                        android.R.drawable.ic_media_play
                    )
                }
            }

            row.addView(
                image,
                LinearLayout.LayoutParams(dp(55), dp(55))
            )

            val info = vertical().apply {
                gravity = Gravity.START
                setPadding(dp(12), 0, 0, 0)
            }

            val name = label(
                item.mediaMetadata.title.toString(),
                15f
            ).apply {
                gravity = Gravity.START
            }

            val artist = label(
                item.mediaMetadata.artist.toString(),
                12f,
                gray
            ).apply {
                gravity = Gravity.START
            }

            info.addView(name)
            info.addView(artist)

            row.addView(
                info,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            row.setOnClickListener {
                player.seekTo(index, 0)
                player.play()
            }

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(4), 0, dp(4))
            }

            songList.addView(row, params)
        }

        songTitle.text = "${songs.size} songs available"
    }

    private fun showEqualizer() {
        val panel = vertical().apply {
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(black)
        }

        panel.addView(label("GROOVE EQUALIZER", 23f, red))

        val dialog = android.app.AlertDialog.Builder(this)
            .setView(panel)
            .setNegativeButton("Close", null)
            .create()

        try {
            if (equalizer == null) {
                equalizer = Equalizer(
                    0,
                    player.audioSessionId
                )
                equalizer?.enabled = true
            }

            val eq = equalizer ?: return
            val range = eq.bandLevelRange

            for (band in 0 until eq.numberOfBands.toInt()) {
                val bandIndex = band.toShort()

                val frequency =
                    eq.getCenterFreq(bandIndex) / 1000

                panel.addView(
                    label("$frequency Hz", 14f)
                )

                val seek = SeekBar(this).apply {
                    max = (range[1] - range[0]).toInt()

                    progress =
                        (eq.getBandLevel(bandIndex) -
                            range[0]).toInt()
                }

                seek.setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {

                        override fun onProgressChanged(
                            bar: SeekBar?,
                            value: Int,
                            fromUser: Boolean
                        ) {
                            if (fromUser) {
                                eq.setBandLevel(
                                    bandIndex,
                                    (value + range[0]).toShort()
                                )
                            }
                        }

                        override fun onStartTrackingTouch(
                            bar: SeekBar?
                        ) {}

                        override fun onStopTrackingTouch(
                            bar: SeekBar?
                        ) {}
                    }
                )

                panel.addView(seek)
            }

            dialog.show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Equalizer unavailable on this phone",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun startVisualizer() {
        if (checkSelfPermission(
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                102
            )
            return
        }

        try {
            visualizer?.release()

            val effect = Visualizer(player.audioSessionId)

            effect.captureSize =
                Visualizer.getCaptureSizeRange()[1]

            effect.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {

                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (waveform == null) return

                        runOnUiThread {
                            if (!player.isPlaying) return@runOnUiThread

                            val count =
                                visualizerLayout.childCount

                            for (i in 0 until count) {
                                val index =
                                    i * waveform.size / count

                                val amplitude =
                                    abs(waveform[index].toInt())

                                val height =
                                    5 + amplitude * 55 / 128

                                val bar =
                                    visualizerLayout.getChildAt(i)

                                bar.layoutParams =
                                    bar.layoutParams.apply {
                                        this.height = dp(height)
                                    }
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

            effect.enabled = true
            visualizer = effect

        } catch (e: Exception) {
            // Some phones do not support audio visualization.
        }
    }

    private fun stopVisualizer() {
        visualizer?.release()
        visualizer = null

        for (i in 0 until visualizerLayout.childCount) {
            val bar = visualizerLayout.getChildAt(i)

            bar.layoutParams =
                bar.layoutParams.apply {
                    height = dp(5)
                }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        visualizer?.release()
        equalizer?.release()
        player.release()
        super.onDestroy()
    }
}
https://chatgpt.com/s/i_6b2d9c18902481918cee39db8131c4f4
