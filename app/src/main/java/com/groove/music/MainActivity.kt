package com.groove.music

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class MainActivity : Activity() {

    private data class Theme(val name: String, val color: Int)

    private val themes = listOf(
        Theme("Ruby", Color.rgb(244, 45, 70)),
        Theme("Ocean", Color.rgb(50, 160, 255)),
        Theme("Violet", Color.rgb(173, 105, 255)),
        Theme("Emerald", Color.rgb(45, 205, 135)),
        Theme("Amber", Color.rgb(255, 176, 55)),
        Theme("Rose", Color.rgb(255, 100, 170)),
        Theme("Cyan", Color.rgb(50, 220, 220)),
        Theme("Lime", Color.rgb(175, 220, 65)),
        Theme("Indigo", Color.rgb(100, 115, 255)),
        Theme("Silver", Color.rgb(205, 215, 230))
    )
    private val visualNames = listOf(
        "Bars", "Wave", "Rings", "Orbit", "Spectrum",
        "Pulse", "Dots", "Mirror", "Lines", "Burst"
    )

    private var player: ExoPlayer? = null
    private lateinit var songList: LinearLayout
    private lateinit var status: TextView
    private lateinit var playButton: Button
    private lateinit var title: TextView
    private lateinit var visualizer: MusicVisualizerView
    private val accentButtons = mutableListOf<Button>()
    private var accentColor = Color.rgb(244, 45, 70)
    private var currentItems: List<MediaItem> = emptyList()
    private var currentNames: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(24), dp(20), dp(16))
            setBackgroundColor(Color.rgb(10, 10, 13))
        }

        title = TextView(this).apply {
            text = "GROOVE"
            textSize = 38f
            setTextColor(accentColor)
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "YOUR MUSIC. YOUR VIBE."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Select a song"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        }

        visualizer = MusicVisualizerView(this).apply {
            accent = accentColor
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(132)
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        val previous = musicButton("PREV")
        playButton = musicButton("PLAY")
        val next = musicButton("NEXT")
        previous.setOnClickListener { player?.seekToPreviousMediaItem() }
        playButton.setOnClickListener {
            if (player?.isPlaying == true) player?.pause() else player?.play()
        }
        next.setOnClickListener { player?.seekToNextMediaItem() }
        controls.addView(previous)
        controls.addView(playButton)
        controls.addView(next)

        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playButton.text = if (isPlaying) "PAUSE" else "PLAY"
                visualizer.isPlaying = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                status.text = mediaItem?.mediaMetadata?.title ?: "Select a song"
            }
        })

        val deviceButton = musicButton("MY MUSIC")
        val addButton = musicButton("ADD FROM PHONE")
        val onlineButton = musicButton("SEARCH YT MUSIC")
        deviceButton.setOnClickListener { requestMusicAccess() }
        addButton.setOnClickListener { openAudioPicker() }

        val onlineSearch = EditText(this).apply {
            hint = "Search YouTube Music"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.DKGRAY)
            setSingleLine(true)
        }
        onlineButton.setOnClickListener {
            val query = onlineSearch.text.toString().trim()
            if (query.isEmpty()) {
                status.text = "Enter a search term for YouTube Music"
            } else {
                val url = "https://music.youtube.com/search?q=${Uri.encode(query)}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }

        val localSearch = EditText(this).apply {
            hint = "Filter songs on this device"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.DKGRAY)
            setSingleLine(true)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    text: CharSequence?, start: Int, count: Int, after: Int
                ) = Unit

                override fun onTextChanged(
                    text: CharSequence?, start: Int, before: Int, count: Int
                ) {
                    filterSongs(text?.toString().orEmpty())
                }

                override fun afterTextChanged(text: android.text.Editable?) = Unit
            })
        }

        songList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val songScroll = ScrollView(this).apply {
            addView(songList)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(status)
        layout.addView(visualizer)
        layout.addView(controls)
        layout.addView(sectionLabel("PLAYER SKIN"))
        layout.addView(selector(themes.map { it.name }) { index ->
            accentColor = themes[index].color
            title.setTextColor(accentColor)
            accentButtons.forEach {
                it.backgroundTintList = ColorStateList.valueOf(accentColor)
            }
            visualizer.accent = accentColor
        })
        layout.addView(sectionLabel("VISUALIZER"))
        layout.addView(selector(visualNames) { index -> visualizer.mode = index })
        layout.addView(actionRow(deviceButton, addButton))
        layout.addView(actionRow(onlineSearch, onlineButton))
        layout.addView(localSearch)
        layout.addView(songScroll)
        setContentView(layout)

        requestMusicAccess()
    }

    private fun musicButton(label: String): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(accentColor)
            accentButtons.add(this)
        }
    }

    private fun selector(labels: List<String>, onSelected: (Int) -> Unit): HorizontalScrollView {
        val choices = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        labels.forEachIndexed { index, label ->
            val button = Button(this).apply {
                text = label
                textSize = 10f
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.rgb(40, 40, 46))
                setOnClickListener { onSelected(index) }
            }
            choices.addView(button)
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(choices)
        }
    }

    private fun sectionLabel(label: String) = TextView(this).apply {
        text = label
        textSize = 11f
        setTextColor(Color.LTGRAY)
        setPadding(dp(2), dp(8), 0, 0)
    }

    private fun actionRow(first: View, second: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(first, LinearLayout.LayoutParams(0, dp(52), 1f))
            addView(second, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun requestMusicAccess() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            loadDeviceMusic()
        } else {
            requestPermissions(arrayOf(permission), 101)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            loadDeviceMusic()
        } else if (requestCode == 101) {
            status.text = "Allow music access to see your songs"
        }
    }

    private fun loadDeviceMusic() {
        val items = mutableListOf<MediaItem>()
        val names = mutableListOf<String>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE)
        contentResolver.query(
            uri,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(titleColumn) ?: "Unknown song"
                val songUri = android.content.ContentUris.withAppendedId(uri, id)
                items.add(mediaItem(songUri, name))
                names.add(name)
            }
        }
        showSongs(items, names)
    }

    private fun openAudioPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, 102)
    }

    @Deprecated("Use the system document picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 102 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some document providers grant access only for the current session.
        }
        val name = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && column >= 0) cursor.getString(column) else null
        } ?: "Selected song"
        val item = mediaItem(uri, name)
        currentItems = currentItems + item
        currentNames = currentNames + name
        player?.addMediaItem(item)
        renderSongs(currentNames.indices.toList())
        status.text = "$name added"
    }

    private fun mediaItem(uri: Uri, name: String): MediaItem {
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
            .build()
    }

    private fun showSongs(items: List<MediaItem>, names: List<String>) {
        currentItems = items
        currentNames = names
        player?.setMediaItems(items)
        player?.prepare()
        renderSongs(items.indices.toList())
    }

    private fun renderSongs(indices: List<Int>) {
        songList.removeAllViews()
        if (indices.isEmpty()) {
            status.text = "No songs found"
            return
        }
        indices.forEach { index ->
            val songButton = Button(this).apply {
                text = currentNames[index]
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.rgb(40, 40, 46))
                setOnClickListener {
                    player?.seekTo(index, 0)
                    player?.play()
                }
            }
            songList.addView(songButton)
        }
        status.text = "${indices.size} songs available"
    }

    private fun filterSongs(query: String) {
        val filtered = currentNames.indices.filter {
            currentNames[it].contains(query, ignoreCase = true)
        }
        renderSongs(filtered)
        if (filtered.isNotEmpty()) status.text = "${filtered.size} songs available"
        else if (currentItems.isNotEmpty()) status.text = "No matching songs"
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
