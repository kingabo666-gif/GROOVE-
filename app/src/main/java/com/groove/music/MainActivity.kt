package com.groove.music

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@UnstableApi
class MainActivity : Activity() {

    data class Song(val id: Long, val title: String, val artist: String, val albumId: Long)
    data class Skin(val name: String, val background: Int, val panel: Int,
                    val accent: Int, val foreground: Int, val muted: Int)

    private fun hex(value: String) = Color.parseColor(value)
    private val skins = listOf(
        Skin("Groove Classic — Red", hex("#101013"), hex("#201C23"), hex("#FF4059"), Color.WHITE, hex("#B9B2BC")),
        Skin("Midnight — Blue", hex("#090F20"), hex("#131F36"), hex("#6598FF"), Color.WHITE, hex("#A7B8D7")),
        Skin("Neon — Purple", hex("#190D22"), hex("#2A1938"), hex("#E77BFF"), Color.WHITE, hex("#CEB3D8")),
        Skin("Gold Edition", hex("#13110C"), hex("#262116"), hex("#ECC269"), Color.WHITE, hex("#C3B99F")),
        Skin("Ice — White and Blue", hex("#EDF3F7"), Color.WHITE, hex("#0078B0"), hex("#172D3A"), hex("#526B79"))
    )
    private var skin = 0
    private val themeColors get() = skins[skin]
    private val bg get() = themeColors.background
    private val panel get() = themeColors.panel
    private val accent get() = themeColors.accent
    private val fg get() = themeColors.foreground
    private val muted get() = themeColors.muted
    private val onAccent get() = if (skin == 4) Color.WHITE else Color.rgb(16, 15, 20)

    private lateinit var player: ExoPlayer
    private val songs = mutableListOf<Song>()
    private val visibleSongs = mutableListOf<Int>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var list: ListView
    private lateinit var adapter: SongsAdapter
    private lateinit var cover: ImageView
    private lateinit var coverFallback: TextView
    private lateinit var titleText: TextView
    private lateinit var artistText: TextView
    private lateinit var timeText: TextView
    private lateinit var durationText: TextView
    private lateinit var countText: TextView
    private lateinit var seek: SeekBar
    private lateinit var playButton: Button
    private lateinit var shuffleButton: Button
    private lateinit var repeatButton: Button
    private lateinit var visualButton: Button
    private lateinit var visualView: MusicVisual

    private var currentSong = 0
    private var seeking = false
    private var visualStyle = 0
    private var query = ""
    private var libraryMessage = "Loading music…"
    private var visualizer: Visualizer? = null
    private var equalizer: Equalizer? = null
    private var visualSession = -1
    private var eqSession = -1
    private var visualPermissionAsked = false
    private var destroyed = false
    private var restoredSongId = -1L
    private var restoredPosition = 0L
    private var restoredPlaying = false

    private val preferences get() = getPreferences(MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        skin = preferences.getInt("skin", 0).coerceIn(skins.indices)
        visualStyle = preferences.getInt("visual", 0).coerceIn(0, 2)
        query = savedInstanceState?.getString("query").orEmpty()
        restoredSongId = savedInstanceState?.getLong("songId", -1L) ?: -1L
        restoredPosition = savedInstanceState?.getLong("position", 0L) ?: 0L
        restoredPlaying = savedInstanceState?.getBoolean("playing", false) ?: false
        visualPermissionAsked = savedInstanceState?.getBoolean("visualAsked", false) ?: false

        player = ExoPlayer.Builder(this).build()
        player.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
        )
        player.setHandleAudioBecomingNoisy(true)
        player.repeatMode = preferences.getInt("repeat", Player.REPEAT_MODE_ALL).coerceIn(0, 2)
        player.shuffleModeEnabled = preferences.getBoolean("shuffle", false)

        buildInterface()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index in songs.indices) {
                    currentSong = index
                    updateSongInfo()
                    adapter.notifyDataSetChanged()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateControls()
                if (isPlaying) {
                    attachEqualizer()
                    attachVisualizer()
                } else {
                    visualView.wave = ByteArray(0)
                    visualView.invalidate()
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                updateControls()
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                updateControls()
            }
            override fun onPlayerError(error: PlaybackException) {
                player.pause()
                updateControls()
                toast("Unable to play this audio file. Try another song.")
            }
        })
        requestMusicPermission()
        handler.post(progressTask)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun rounded(color: Int, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun buttonBackground(color: Int, radius: Int = 20): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(0x337F7F7F), rounded(color, radius), null)

    private fun label(value: String, size: Float, color: Int = fg, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun action(value: String, primary: Boolean = false, run: () -> Unit): Button =
        Button(this).apply {
            text = value
            textSize = 13f
            isAllCaps = false
            setTextColor(if (primary) onAccent else fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(4), 0, dp(4), 0)
            background = buttonBackground(if (primary) accent else panel)
            setOnClickListener { run() }
        }

    private fun weighted(row: LinearLayout, view: View, height: Int, weight: Float = 1f) {
        row.addView(view, LinearLayout.LayoutParams(0, dp(height), weight).apply {
            marginStart = dp(3)
            marginEnd = dp(3)
        })
    }

    private fun buildInterface() {
        seeking = false
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 23) {
            window.decorView.systemUiVisibility = if (skin == 4)
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
                else 0
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            // Make room for system bars even when targeting edge-to-edge Android.
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() or
                        android.view.WindowInsets.Type.displayCutout())
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                }
                insets
            }
        }
        list = ListView(this).apply {
            divider = null
            dividerHeight = 0
            setBackgroundColor(bg)
            cacheColorHint = Color.TRANSPARENT
            isVerticalScrollBarEnabled = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            clipToPadding = false
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
            isFocusableInTouchMode = true
        }

        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("Groove", 31f, fg, true), LinearLayout.LayoutParams(0, dp(48), 1f))
        top.addView(action("Skins") { showSkins() }, LinearLayout.LayoutParams(dp(82), dp(46)))
        header.addView(top)
        header.addView(label("Now playing", 13f, muted, true))

        val artSize = minOf((resources.displayMetrics.widthPixels - dp(36)).coerceAtLeast(dp(100)), dp(350))
        val artwork = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(panel, bg)).apply { cornerRadius = dp(24).toFloat() }
            clipToOutline = true
        }
        coverFallback = label("♫", 100f, accent).apply { gravity = Gravity.CENTER }
        artwork.addView(coverFallback, FrameLayout.LayoutParams(-1, -1))
        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Album artwork"
        }
        artwork.addView(cover, FrameLayout.LayoutParams(-1, -1))
        header.addView(artwork, LinearLayout.LayoutParams(artSize, artSize).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(12)
            bottomMargin = dp(18)
        })

        titleText = label("Your music", 25f, fg, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        artistText = label("Choose a song to listen", 15f, muted).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        header.addView(titleText)
        header.addView(artistText)

        visualView = MusicVisual().apply { background = rounded(panel, 16) }
        header.addView(visualView, LinearLayout.LayoutParams(-1, dp(74)).apply {
            topMargin = dp(14)
            bottomMargin = dp(4)
        })

        seek = SeekBar(this).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(muted)
            thumbTintList = ColorStateList.valueOf(accent)
            contentDescription = "Playback position"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(s: SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(s: SeekBar?) {
                    val duration = player.duration
                    if (duration > 0 && s != null && player.isCurrentMediaItemSeekable) {
                        player.seekTo(duration * s.progress / 1000L)
                    }
                    seeking = false
                }
                override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && player.duration > 0) {
                        timeText.text = formatTime(player.duration * progress / 1000L)
                    }
                }
            })
        }
        header.addView(seek)
        val times = LinearLayout(this)
        timeText = label("0:00", 12f, muted)
        durationText = label("0:00", 12f, muted).apply { gravity = Gravity.END }
        times.addView(timeText, LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(durationText, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(times)

        val transport = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        weighted(transport, action("Previous") { previousSong() }, 56)
        playButton = action("▶ Play", true) { togglePlayback() }.apply { textSize = 17f }
        weighted(transport, playButton, 64, 1.4f)
        weighted(transport, action("Next") { nextSong() }, 56)
        header.addView(transport, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val modes = LinearLayout(this)
        shuffleButton = action("Shuffle") {
            player.shuffleModeEnabled = !player.shuffleModeEnabled
            preferences.edit().putBoolean("shuffle", player.shuffleModeEnabled).apply()
            updateControls()
        }
        repeatButton = action("Repeat") {
            player.repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                else -> Player.REPEAT_MODE_ALL
            }
            preferences.edit().putInt("repeat", player.repeatMode).apply()
            updateControls()
        }
        visualButton = action("Visual") {
            if (!hasVisualPermission()) {
                requestVisualPermission()
            } else {
                visualStyle = (visualStyle + 1) % 3
                preferences.edit().putInt("visual", visualStyle).apply()
                attachVisualizer()
                visualView.invalidate()
                updateControls()
            }
        }
        weighted(modes, shuffleButton, 48)
        weighted(modes, repeatButton, 48)
        weighted(modes, visualButton, 48)
        weighted(modes, action("EQ") { showEqualizer() }, 48)
        header.addView(modes, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val libraryHeader = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        libraryHeader.addView(label("My songs", 24f, fg, true), LinearLayout.LayoutParams(0, dp(48), 1f))
        libraryHeader.addView(action("↻") { requestMusicPermission() }.apply {
            contentDescription = "Refresh music library"
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        libraryHeader.addView(action("Play all") { if (songs.isNotEmpty()) playSong(0) }, LinearLayout.LayoutParams(dp(82), dp(48)).apply {
            marginStart = dp(6)
        })
        header.addView(libraryHeader, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        val search = EditText(this).apply {
            hint = "Search songs or artists"
            setHintTextColor(muted)
            setTextColor(fg)
            setSingleLine(true)
            textSize = 15f
            background = rounded(panel, 14)
            setPadding(dp(14), 0, dp(14), 0)
            setText(query)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString().orEmpty()
                    filterSongs()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        header.addView(search, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        countText = label("", 13f, muted)
        header.addView(countText, LinearLayout.LayoutParams(-1, dp(36)))

        list.addHeaderView(header, null, false)
        adapter = SongsAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            visibleSongs.getOrNull(position - list.headerViewsCount)?.let { playSong(it) }
        }
        setContentView(root)
        header.requestFocus()
        filterSongs()
        updateSongInfo()
        updateControls()
        updateProgress()
    }

    private fun requestMusicPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            loadSongs()
        } else {
            requestPermissions(arrayOf(permission), 100)
        }
    }

    private fun hasVisualPermission() = Build.VERSION.SDK_INT < 23 ||
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestVisualPermission() {
        if (hasVisualPermission()) {
            attachVisualizer()
        } else {
            visualPermissionAsked = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            100 -> if (granted) loadSongs() else {
                libraryMessage = "Music access denied. Tap refresh to try again."
                filterSongs()
                updateSongInfo()
            }
            101 -> if (granted) attachVisualizer() else toast("Audio visualization is off. Music can still play.")
        }
    }

    private fun loadSongs() {
        val oldSongId = songs.getOrNull(currentSong)?.id ?: restoredSongId
        val oldPosition = if (player.mediaItemCount > 0) player.currentPosition else restoredPosition
        val wasPlaying = if (player.mediaItemCount > 0) player.playWhenReady else restoredPlaying
        val found = mutableListOf<Song>()
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM_ID)
        try {
            contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection,
                null, null, MediaStore.Audio.Media.TITLE + " ASC")?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                while (cursor.moveToNext()) {
                    found.add(Song(cursor.getLong(id), cursor.getString(title) ?: "Unknown song",
                        cursor.getString(artist)?.takeUnless { it == "<unknown>" } ?: "Unknown artist",
                        cursor.getLong(album)))
                }
            }
            libraryMessage = "No songs found. Add audio files to your phone."
        } catch (e: Exception) {
            libraryMessage = "Unable to read music storage. Try refresh."
            toast(libraryMessage)
            if (songs.isNotEmpty()) return
        }

        player.pause()
        songs.clear()
        songs.addAll(found)
        val restoredIndex = songs.indexOfFirst { it.id == oldSongId }
        currentSong = restoredIndex.coerceAtLeast(0)
        if (songs.isEmpty()) {
            player.clearMediaItems()
        } else {
            // Keep the complete playlist inside ExoPlayer for shuffle, repeat and auto-next.
            val items = songs.map { song ->
                MediaItem.Builder()
                    .setMediaId(song.id.toString())
                    .setUri(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).build())
                    .build()
            }
            player.setMediaItems(items, currentSong, if (restoredIndex >= 0) oldPosition else 0L)
            player.prepare()
            if (wasPlaying && restoredIndex >= 0) player.play()
        }
        restoredSongId = -1
        restoredPosition = 0
        restoredPlaying = false
        filterSongs()
        updateSongInfo()
        updateControls()
    }

    private fun filterSongs() {
        visibleSongs.clear()
        val term = query.trim()
        songs.indices.forEach { i ->
            if (songs[i].title.contains(term, true) || songs[i].artist.contains(term, true)) visibleSongs.add(i)
        }
        if (::adapter.isInitialized) adapter.notifyDataSetChanged()
        if (::countText.isInitialized) countText.text = when {
            songs.isEmpty() -> libraryMessage
            visibleSongs.isEmpty() -> "No matching songs"
            term.isEmpty() -> "${songs.size} songs"
            else -> "${visibleSongs.size} of ${songs.size} songs"
        }
    }

    private inner class SongsAdapter : BaseAdapter() {
        override fun getCount() = visibleSongs.size
        override fun getItem(position: Int) = songs[visibleSongs[position]]
        override fun getItemId(position: Int) = getItem(position).id
        override fun hasStableIds() = true

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(8), dp(18), dp(8))
                layoutParams = AbsListView.LayoutParams(-1, dp(72))
                addView(label("♫", 21f, accent).apply { gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(dp(48), dp(48)))
                val details = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(label("", 15f, fg, true).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(label("", 13f, muted).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
                addView(details, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(12) })
                addView(label("›", 24f, muted).apply { gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(dp(30), -1))
            }
            val selected = visibleSongs[position] == currentSong
            val music = row.getChildAt(0) as TextView
            music.background = rounded(if (selected) accent else panel, 13)
            music.text = if (selected) (if (player.isPlaying) "Ⅱ" else "▶") else "♫"
            music.setTextColor(if (selected) onAccent else accent)
            val details = row.getChildAt(1) as LinearLayout
            (details.getChildAt(0) as TextView).apply {
                text = getItem(position).title
                setTextColor(if (selected) accent else fg)
            }
            (details.getChildAt(1) as TextView).text = getItem(position).artist
            return row
        }
    }

    private fun playSong(index: Int) {
        if (index !in songs.indices || index >= player.mediaItemCount) return
        player.seekToDefaultPosition(index)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        if (!hasVisualPermission() && !visualPermissionAsked) requestVisualPermission()
    }

    private fun togglePlayback() {
        if (songs.isEmpty()) { toast("No songs available"); return }
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
            if (!hasVisualPermission() && !visualPermissionAsked) requestVisualPermission()
        }
    }

    private fun previousSong() {
        if (songs.isEmpty()) return
        if (player.currentPosition > 3000) player.seekTo(0L)
        else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
        else player.seekToDefaultPosition(0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    private fun nextSong() {
        if (songs.isEmpty()) return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        } else toast("End of playlist")
    }

    private fun updateSongInfo() {
        val song = songs.getOrNull(currentSong)
        titleText.text = song?.title ?: "Your music"
        artistText.text = song?.artist ?: "Choose a song to listen"
        cover.setImageDrawable(null)
        coverFallback.visibility = View.VISIBLE
        if (song == null) return
        try {
            val artUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), song.albumId)
            cover.setImageURI(artUri)
            if (cover.drawable != null) coverFallback.visibility = View.INVISIBLE
        } catch (_: Exception) {
            cover.setImageDrawable(null)
        }
    }

    private fun updateControls() {
        if (!::playButton.isInitialized) return
        val playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playerError == null
        playButton.text = if (playing) "Ⅱ Pause" else "▶ Play"
        playButton.contentDescription = if (playing) "Pause" else "Play"
        shuffleButton.text = if (player.shuffleModeEnabled) "Shuffle on" else "Shuffle"
        repeatButton.text = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> "Repeat 1"
            Player.REPEAT_MODE_ALL -> "Repeat all"
            else -> "Repeat off"
        }
        shuffleButton.setTextColor(if (player.shuffleModeEnabled) accent else fg)
        repeatButton.setTextColor(if (player.repeatMode != Player.REPEAT_MODE_OFF) accent else fg)
        visualButton.text = arrayOf("Bars", "Wave", "Ring")[visualStyle]
        if (::adapter.isInitialized) adapter.notifyDataSetChanged()
    }

    private fun formatTime(ms: Long): String {
        val seconds = ms.coerceAtLeast(0L) / 1000L
        return if (seconds >= 3600L) "%d:%02d:%02d".format(seconds / 3600, (seconds / 60) % 60, seconds % 60)
        else "%d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun updateProgress() {
        val duration = player.duration.coerceAtLeast(0L)
        val position = player.currentPosition.coerceAtLeast(0L)
        seek.isEnabled = duration > 0L && player.isCurrentMediaItemSeekable
        if (!seeking) {
            seek.progress = if (duration > 0L) ((position.toDouble() / duration) * 1000).toInt().coerceIn(0, 1000) else 0
            timeText.text = formatTime(position)
        }
        durationText.text = formatTime(duration)
    }

    private val progressTask = object : Runnable {
        override fun run() {
            if (destroyed) return
            updateProgress()
            if (player.isPlaying) {
                if (player.audioSessionId != eqSession) attachEqualizer()
                if (hasVisualPermission() && player.audioSessionId != visualSession) attachVisualizer()
            }
            handler.postDelayed(this, 300L)
        }
    }

    private fun attachEqualizer() {
        val session = player.audioSessionId
        if (session <= 0 || session == eqSession) return
        runCatching { equalizer?.release() }
        equalizer = null
        eqSession = session
        try {
            equalizer = Equalizer(0, session).apply {
                val range = bandLevelRange
                for (i in 0 until numberOfBands.toInt())
                    setBandLevel(i.toShort(), preferences.getInt("eq_$i", 0).coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                enabled = true
            }
        } catch (_: Exception) { equalizer = null }
    }

    private fun attachVisualizer() {
        if (!hasVisualPermission()) return
        val session = player.audioSessionId
        if (session <= 0 || session == visualSession) return
        runCatching { visualizer?.release() }
        visualizer = null
        visualSession = session
        try {
            val effect = Visualizer(session)
            visualizer = effect
            val range = Visualizer.getCaptureSizeRange()
            effect.captureSize = minOf(range[1], maxOf(range[0], 512))
            effect.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                    val copy = waveform?.clone() ?: return
                    handler.post {
                        if (!destroyed && v === visualizer && player.isPlaying) {
                            visualView.wave = copy
                            visualView.invalidate()
                        }
                    }
                }
                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
            }, Visualizer.getMaxCaptureRate() / 2, true, false)
            effect.enabled = true
        } catch (_: Exception) {
            runCatching { visualizer?.release() }
            visualizer = null
        }
    }

    inner class MusicVisual : View(this@MainActivity) {
        var wave = ByteArray(0)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()

        private fun sample(i: Int, n: Int): Float {
            if (wave.isEmpty()) return 0f
            val byte = wave[(i * wave.size / n).coerceIn(wave.indices)].toInt() and 0xFF
            return (byte - 128) / 128f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val center = h / 2f
            val pad = dp(12).toFloat()
            paint.color = accent
            paint.strokeWidth = dp(2).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            paint.style = Paint.Style.STROKE

            when (visualStyle) {
                0 -> {
                    val count = 42
                    val step = (w - 2 * pad) / count
                    paint.strokeWidth = minOf(dp(4).toFloat(), step * 0.65f).coerceAtLeast(1f)
                    for (i in 0 until count) {
                        val amplitude = dp(2) + abs(sample(i, count)) * h * 0.42f
                        val x = pad + (i + 0.5f) * step
                        canvas.drawLine(x, center - amplitude, x, center + amplitude, paint)
                    }
                }
                1 -> {
                    path.reset()
                    val count = 120
                    for (i in 0 until count) {
                        val x = pad + i * (w - 2 * pad) / (count - 1)
                        val y = center + sample(i, count) * h * 0.38f
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    canvas.drawPath(path, paint)
                }
                else -> {
                    path.reset()
                    val count = 100
                    val radius = minOf(w, h) * 0.27f
                    for (i in 0 until count) {
                        val angle = i * 2 * PI / count
                        val r = radius * (1f + abs(sample(i, count)) * 0.6f)
                        val x = w / 2 + (cos(angle) * r).toFloat()
                        val y = center + (sin(angle) * r).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    canvas.drawPath(path, paint)
                }
            }
        }
    }

    private fun showSkins() {
        AlertDialog.Builder(this)
            .setTitle("Choose your Groove skin")
            .setSingleChoiceItems(skins.map { it.name }.toTypedArray(), skin) { dialog, which ->
                skin = which
                preferences.edit().putInt("skin", skin).apply()
                dialog.dismiss()
                buildInterface()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEqualizer() {
        attachEqualizer()
        val eq = equalizer ?: run { toast("Start a song first. Equalizer support depends on your device."); return }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        val range = eq.bandLevelRange
        val sliders = mutableListOf<SeekBar>()
        try {
            for (i in 0 until eq.numberOfBands.toInt()) {
                val band = i.toShort()
                val frequency = eq.getCenterFreq(band) / 1000
                val level = TextView(this)
                fun updateLabel(value: Int) { level.text = "$frequency Hz    ${value / 100f} dB" }
                updateLabel(eq.getBandLevel(band).toInt())
                layout.addView(level)
                val slider = SeekBar(this).apply {
                    max = range[1].toInt() - range[0].toInt()
                    progress = eq.getBandLevel(band).toInt() - range[0].toInt()
                    progressTintList = ColorStateList.valueOf(accent)
                    thumbTintList = ColorStateList.valueOf(accent)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onStartTrackingTouch(s: SeekBar?) {}
                        override fun onStopTrackingTouch(s: SeekBar?) {}
                        override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                            val value = progress + range[0].toInt()
                            updateLabel(value)
                            if (fromUser) runCatching {
                                eq.setBandLevel(band, value.toShort())
                                preferences.edit().putInt("eq_$i", value).apply()
                            }
                        }
                    })
                }
                sliders.add(slider)
                layout.addView(slider)
            }
        } catch (_: Exception) {
            toast("Equalizer unavailable on this device")
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Groove Equalizer")
            .setView(ScrollView(this).apply { addView(layout) })
            .setPositiveButton("Done", null)
            .setNeutralButton("Reset", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                for (i in sliders.indices) runCatching {
                    eq.setBandLevel(i.toShort(), 0)
                    sliders[i].progress = -range[0].toInt()
                    preferences.edit().putInt("eq_$i", 0).apply()
                }
            }
        }
        dialog.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("songId", songs.getOrNull(currentSong)?.id ?: -1L)
        outState.putLong("position", player.currentPosition)
        outState.putBoolean("playing", player.playWhenReady && player.playbackState != Player.STATE_ENDED)
        outState.putString("query", query)
        outState.putBoolean("visualAsked", visualPermissionAsked)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        runCatching { visualizer?.release() }
        runCatching { equalizer?.release() }
        player.release()
        super.onDestroy()
    }
}
