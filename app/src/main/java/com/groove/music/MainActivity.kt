package com.groove.music

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var songList: LinearLayout
    private lateinit var status: TextView
    private lateinit var playButton: Button
    private var currentItems: List<MediaItem> = emptyList()
    private var currentNames: List<String> = emptyList()

    private val red = Color.RED
    private val white = Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        player = ExoPlayer.Builder(this).build()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 30, 20, 30)
            setBackgroundColor(Color.BLACK)
        }

        val title = TextView(this).apply {
            text = "GROOVE"
            textSize = 38f
            setTextColor(red)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "YOUR MUSIC. YOUR VIBE."
            textSize = 15f
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            text = "Select a song"
            textSize = 16f
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
        }

        fun musicButton(label: String): Button {
            return Button(this).apply {
                text = label
                textSize = 12f
                setTextColor(white)
                backgroundTintList =
                    ColorStateList.valueOf(red)
            }
        }

        val previous = musicButton("PREV")
        playButton = musicButton("PLAY")
        val next = musicButton("NEXT")

        previous.setOnClickListener {
            player?.seekToPreviousMediaItem()
        }

        playButton.setOnClickListener {
            if (player?.isPlaying == true) {
                player?.pause()
            } else {
                player?.play()
            }
        }

        next.setOnClickListener {
            player?.seekToNextMediaItem()
        }

        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playButton.text =
                    if (isPlaying) "PAUSE" else "PLAY"
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                status.text =
                    mediaItem?.mediaMetadata?.title
                        ?: "Select a song"
            }
        })

        controls.addView(previous)
        controls.addView(playButton)
        controls.addView(next)

        val deviceButton = musicButton("MY MUSIC")
        val onlineButton = musicButton("ONLINE MUSIC")

        deviceButton.setOnClickListener {
            requestMusicAccess()
        }

        onlineButton.setOnClickListener {
            loadOnlineMusic()
        }

        val search = EditText(this).apply {
            hint = "Search songs"
            setHintTextColor(Color.LTGRAY)
            setTextColor(white)
            backgroundTintList = ColorStateList.valueOf(Color.DKGRAY)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(
                    text: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) = Unit

                override fun onTextChanged(
                    text: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    filterSongs(text?.toString().orEmpty())
                }

                override fun afterTextChanged(text: Editable?) = Unit
            })
        }

        songList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this).apply {
            addView(songList)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(status)
        layout.addView(controls)
        layout.addView(deviceButton)
        layout.addView(onlineButton)
        layout.addView(search)
        layout.addView(scroll)

        setContentView(layout)

        requestMusicAccess()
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

        if (requestCode == 101 &&
            grantResults.isNotEmpty() &&
            grantResults[0] ==
            PackageManager.PERMISSION_GRANTED) {
            loadDeviceMusic()
        } else {
            status.text = "Allow music access to see your songs"
        }
    }

    private fun loadDeviceMusic() {
        val items = mutableListOf<MediaItem>()
        val names = mutableListOf<String>()

        val uri =
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE
        )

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

            val titleColumn = cursor.getColumnIndexOrThrow(
                MediaStore.Audio.Media.TITLE
            )

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(titleColumn)

                val songUri =
                    android.content.ContentUris
                        .withAppendedId(uri, id)

                val metadata =
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle(name)
                        .build()

                items.add(
                    MediaItem.Builder()
                        .setUri(songUri)
                        .setMediaMetadata(metadata)
                        .build()
                )

                names.add(name)
            }
        }

        showSongs(items, names)
    }

    private fun loadOnlineMusic() {
        val items = (1..3).map {
            MediaItem.Builder()
                .setUri(
                    "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$it.mp3"
                )
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle("Online Song $it")
                        .build()
                )
                .build()
        }

        showSongs(
            items,
            listOf(
                "Online Song 1",
                "Online Song 2",
                "Online Song 3"
            )
        )
    }

    private fun showSongs(
        items: List<MediaItem>,
        names: List<String>
    ) {
        songList.removeAllViews()
        currentItems = items
        currentNames = names
        player?.setMediaItems(items)
        player?.prepare()

        if (items.isEmpty()) {
            status.text = "No songs found"
            return
        }

        names.forEachIndexed { index, name ->
            val songButton = Button(this).apply {
                text = name
                setTextColor(white)
                backgroundTintList =
                    ColorStateList.valueOf(
                        Color.DKGRAY
                    )

                setOnClickListener {
                    player?.seekTo(index, 0)
                    player?.play()
                }
            }

            songList.addView(songButton)
        }

        status.text = "${items.size} songs available"
    }

    private fun filterSongs(query: String) {
        if (currentItems.isEmpty()) {
            return
        }

        val filtered = currentNames.indices
            .filter { index ->
                currentNames[index].contains(query, ignoreCase = true)
            }

        val items = filtered.map { currentItems[it] }
        val names = filtered.map { currentNames[it] }

        songList.removeAllViews()
        if (items.isEmpty()) {
            status.text = "No matching songs"
            return
        }

        names.forEachIndexed { index, name ->
            val songButton = Button(this).apply {
                text = name
                setTextColor(white)
                backgroundTintList = ColorStateList.valueOf(Color.DKGRAY)
                setOnClickListener {
                    val sourceIndex = filtered[index]
                    player?.seekTo(sourceIndex, 0)
                    player?.play()
                }
            }
            songList.addView(songButton)
        }
        status.text = "${names.size} songs available"
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
