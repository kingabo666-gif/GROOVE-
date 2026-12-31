package com.groove.music

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.Editable
import android.text.TextWatcher
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

private data class GroovePalette(
    val name: String,
    val background: Int,
    val surface: Int,
    val accent: Int,
    val text: Int,
    val muted: Int
)

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var root: LinearLayout
    private lateinit var brandTitle: TextView
    private lateinit var headline: TextView
    private lateinit var subtitle: TextView
    private lateinit var libraryTitle: TextView
    private lateinit var songList: LinearLayout
    private lateinit var status: TextView
    private lateinit var trackTitle: TextView
    private lateinit var trackArtist: TextView
    private lateinit var artwork: ImageView
    private lateinit var artworkFallback: TextView
    private lateinit var themeHeading: TextView
    private lateinit var playButton: Button
    private lateinit var saveButton: Button
    private lateinit var shareButton: Button
    private lateinit var search: EditText
    private lateinit var savedButton: Button
    private lateinit var themeButtons: List<TextView>
    private lateinit var themeLabel: TextView

    private var currentItems: List<MediaItem> = emptyList()
    private var currentNames: List<String> = emptyList()
    private var currentArtists: List<String> = emptyList()
    private var currentUris: List<Uri> = emptyList()
    private var pendingSharedItem: MediaItem? = null
    private var filteredIndices: List<Int> = emptyList()
    private var showSavedOnly = false
    private var favoriteUris = emptySet<String>()
    private val styledButtons = mutableListOf<Pair<Button, Boolean>>()

    private val preferences by lazy {
        getSharedPreferences("groove_preferences", MODE_PRIVATE)
    }

    private val palettes = listOf(
        GroovePalette(
            "Ember", Color.rgb(13, 14, 18), Color.rgb(29, 30, 37),
            Color.rgb(255, 75, 72), Color.WHITE, Color.rgb(164, 167, 179)
        ),
        GroovePalette(
            "Ocean", Color.rgb(8, 17, 29), Color.rgb(20, 36, 54),
            Color.rgb(63, 180, 255), Color.WHITE, Color.rgb(163, 187, 207)
        ),
        GroovePalette(
            "Violet", Color.rgb(20, 13, 30), Color.rgb(39, 27, 55),
            Color.rgb(186, 117, 255), Color.WHITE, Color.rgb(188, 171, 207)
        ),
        GroovePalette(
            "Forest", Color.rgb(10, 22, 18), Color.rgb(24, 42, 34),
            Color.rgb(72, 205, 137), Color.WHITE, Color.rgb(164, 190, 177)
        ),
        GroovePalette(
            "Sunset", Color.rgb(31, 16, 13), Color.rgb(52, 30, 24),
            Color.rgb(255, 143, 71), Color.WHITE, Color.rgb(206, 174, 160)
        ),
        GroovePalette(
            "Rose", Color.rgb(28, 14, 21), Color.rgb(48, 26, 37),
            Color.rgb(255, 105, 166), Color.WHITE, Color.rgb(203, 169, 186)
        ),
        GroovePalette(
            "Ice", Color.rgb(12, 21, 27), Color.rgb(27, 40, 48),
            Color.rgb(101, 224, 232), Color.WHITE, Color.rgb(167, 192, 198)
        ),
        GroovePalette(
            "Gold", Color.rgb(25, 21, 12), Color.rgb(45, 37, 22),
            Color.rgb(239, 190, 69), Color.WHITE, Color.rgb(197, 184, 153)
        ),
        GroovePalette(
            "Midnight", Color.rgb(9, 12, 24), Color.rgb(24, 28, 48),
            Color.rgb(119, 139, 255), Color.WHITE, Color.rgb(165, 171, 197)
        ),
        GroovePalette(
            "Neon", Color.rgb(13, 17, 18), Color.rgb(27, 36, 35),
            Color.rgb(90, 245, 190), Color.WHITE, Color.rgb(164, 192, 182)
        )
    )

    private var palette = palettes.first()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(13, 14, 18)
        window.navigationBarColor = Color.rgb(13, 14, 18)
        window.decorView.systemUiVisibility = 0
        palette = palettes.firstOrNull { it.name == preferences.getString("theme", null) }
            ?: palettes.first()
        favoriteUris = preferences.getStringSet("saved_tracks", emptySet())?.toSet() ?: emptySet()
        player = ExoPlayer.Builder(this).build()
        setContentView(buildUi())
        applyPalette()
        observePlayer()
        pendingSharedItem = incomingAudioItem(intent)
        pendingSharedItem?.let { item ->
            currentItems = listOf(item)
            currentNames = listOf(item.mediaMetadata.title?.toString() ?: "Shared track")
            currentArtists = listOf(item.mediaMetadata.artist?.toString() ?: "Shared from Groove")
            item.localConfiguration?.uri?.let { currentUris = listOf(it) }
            player?.setMediaItem(item)
            player?.prepare()
            player?.play()
            updateNowPlaying(item)
            status.text = "Shared track received"
            renderSongs()
        }
        requestMusicAccess()
    }

    private fun buildUi(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(28))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandTitle = TextView(this).apply {
            text = "GROOVE"
            textSize = 25f
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        themeLabel = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        header.addView(brandTitle, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(themeLabel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(44)
        ))

        headline = TextView(this).apply {
            text = "Your music,\nyour moment."
            textSize = 31f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(4))
        }
        subtitle = TextView(this).apply {
            text = "A little more color for every track."
            textSize = 14f
        }

        val artCard = FrameLayout(this).apply {
            background = rounded(palette.surface, 28f)
            clipToOutline = true
        }
        artwork = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        artworkFallback = TextView(this).apply {
            text = "♫"
            textSize = 92f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
        }
        artCard.addView(artwork, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        artCard.addView(artworkFallback, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        content.addView(artCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(226)
        ).apply { topMargin = dp(20) })

        status = TextView(this).apply {
            text = "Choose a track from your library"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(4))
        }
        trackTitle = TextView(this).apply {
            text = "Nothing playing"
            textSize = 21f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(2))
        }
        trackArtist = TextView(this).apply {
            text = "Groove player"
            textSize = 14f
            gravity = Gravity.CENTER
        }
        content.addView(status)
        content.addView(trackTitle)
        content.addView(trackArtist)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
        }
        val previous = musicButton("Previous", false).apply {
            setOnClickListener { player?.seekToPreviousMediaItem() }
        }
        playButton = musicButton("Play", true).apply {
            setOnClickListener {
                if (player?.isPlaying == true) player?.pause() else player?.play()
            }
        }
        val next = musicButton("Next", false).apply {
            setOnClickListener { player?.seekToNextMediaItem() }
        }
        controls.addView(previous, buttonParams())
        controls.addView(playButton, buttonParams())
        controls.addView(next, buttonParams())
        content.addView(controls)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        saveButton = musicButton("Save track", false).apply {
            setOnClickListener { toggleSavedTrack() }
        }
        shareButton = musicButton("Share track", false).apply {
            setOnClickListener { shareCurrentTrack() }
        }
        actions.addView(saveButton, buttonParams())
        actions.addView(shareButton, buttonParams())
        content.addView(actions)

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(22), 0, dp(10))
        }
        search = EditText(this).apply {
            hint = "Search your library"
            textSize = 14f
            singleLine = true
            setPadding(dp(14), 0, dp(14), 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderSongs()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        val onlineSearch = musicButton("YT Music", true).apply {
            setOnClickListener { searchYouTubeMusic() }
        }
        searchRow.addView(search, LinearLayout.LayoutParams(0, dp(50), 1f))
        searchRow.addView(onlineSearch, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(50)
        ).apply { leftMargin = dp(8) })
        content.addView(searchRow)

        themeHeading = TextView(this).apply {
            text = "Choose your look"
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(14), 0, dp(10))
        }
        content.addView(themeHeading)
        val themes = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val themeContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        themeButtons = palettes.map { option ->
            TextView(this).apply {
                text = option.name
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = rounded(option.surface, 20f)
                setOnClickListener { selectPalette(option) }
            }.also { themeContainer.addView(it, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(8) }) }
        }
        themes.addView(themeContainer)
        content.addView(themes)

        val libraryHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(24), 0, dp(8))
        }
        libraryTitle = TextView(this).apply {
            text = "Your library"
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
        }
        savedButton = musicButton("Saved", false).apply {
            setOnClickListener {
                showSavedOnly = !showSavedOnly
                text = if (showSavedOnly) "All tracks" else "Saved"
                renderSongs()
            }
        }
        libraryHeader.addView(libraryTitle, LinearLayout.LayoutParams(0, dp(44), 1f))
        libraryHeader.addView(savedButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(42)
        ))
        content.addView(libraryHeader)
        songList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(songList)
        root.addView(scroll)
        return root
    }

    private fun observePlayer() {
        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playButton.text = if (isPlaying) "Pause" else "Play"
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateNowPlaying(mediaItem)
            }
        })
    }

    private fun requestMusicAccess() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } elseif (filtered.isNotEmpty()) status.text = "${filtered.size} songs available" {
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
        val artists = mutableListOf<String>()
        val uris = mutableListOf<Uri>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID
        )
        contentResolver.query(
            collection,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Unknown track"
                val artist = cursor.getString(artistColumn)?.takeUnless { it == "<unknown>" }
                    ?: "Unknown artist"
                val audioUri = ContentUris.withAppendedId(collection, id)
                val albumArtUri = Uri.parse(
                    "content://media/external/audio/albumart/${cursor.getLong(albumIdColumn)}"
                )
                val metadata = MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setArtworkUri(albumArtUri)
                    .build()
                items.add(MediaItem.Builder().setUri(audioUri).setMediaMetadata(metadata).build())
                names.add(title)
                artists.add(artist)
                uris.add(audioUri)
            }
        }
        pendingSharedItem?.let { item ->
            items.add(item)
            names.add(item.mediaMetadata.title?.toString() ?: "Shared track")
            artists.add(item.mediaMetadata.artist?.toString() ?: "Shared from Groove")
        }
        currentItems = items
        currentNames = names
        currentArtists = artists
        val sharedUri = pendingSharedItem?.localConfiguration?.uri
        currentUris = if (sharedUri == null) uris else uris + sharedUri
        player?.setMediaItems(items)
        player?.prepare()
        if (pendingSharedItem != null && items.isNotEmpty()) {
            player?.seekTo(items.lastIndex, 0)
            player?.play()
        }
        renderSongs()
        updateNowPlaying(player?.currentMediaItem)
        status.text = if (items.isEmpty()) "No music found on this device" else "${items.size} tracks in your library"
    }

    private fun incomingAudioItem(source: Intent?): MediaItem? {
        if (source?.action != Intent.ACTION_SEND || source.type?.startsWith("audio/") != true) {
            return null
        }
        val uri = (source.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            ?: source.clipData?.getItemAt(0)?.uri
            ?: return null
        val title = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Shared track"
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist("Shared from Groove")
                    .build()
            )
            .build()
    }

    private fun renderSongs() {
        if (!::songList.isInitialized) return
        val query = search.text?.toString()?.trim().orEmpty()
        filteredIndices = currentItems.indices.filter { index ->
            (!showSavedOnly || currentUris[index].toString() in favoriteUris) &&
                (query.isBlank() ||
                    currentNames[index].contains(query, ignoreCase = true) ||
                    currentArtists[index].contains(query, ignoreCase = true))
        }
        songList.removeAllViews()
        if (filteredIndices.isEmpty()) {
            val empty = TextView(this).apply {
                text = if (currentItems.isEmpty()) "Your songs will appear here." else "No matching tracks."
                textSize = 14f
                setTextColor(palette.muted)
                setPadding(dp(14), dp(18), dp(14), dp(18))
            }
            songList.addView(empty)
            return
        }
        filteredIndices.forEach { index ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), dp(12), dp(15), dp(12))
                background = rounded(palette.surface, 16f)
                setOnClickListener { playTrack(index) }
            }
            val title = TextView(this).apply {
                text = currentNames[index]
                textSize = 15f
                setTextColor(palette.text)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
            }
            val artist = TextView(this).apply {
                text = currentArtists[index]
                textSize = 12f
                setTextColor(palette.muted)
                setPadding(0, dp(3), 0, 0)
                maxLines = 1
            }
            row.addView(title)
            row.addView(artist)
            songList.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
    }

    private fun playTrack(index: Int) {
        player?.seekTo(index, 0)
        player?.play()
        updateNowPlaying(currentItems.getOrNull(index))
    }

    private fun updateNowPlaying(item: MediaItem?) {
        trackTitle.text = item?.mediaMetadata?.title ?: "Nothing playing"
        trackArtist.text = item?.mediaMetadata?.artist ?: "Groove player"
        val artUri = item?.mediaMetadata?.artworkUri
        artwork.setImageURI(artUri)
        val hasArtwork = artUri != null && artwork.drawable != null
        artwork.visibility = if (hasArtwork) View.VISIBLE else View.GONE
        artworkFallback.visibility = if (hasArtwork) View.GONE else View.VISIBLE
        artworkFallback.text = "♫"
        updateSavedButton()
    }

    private fun toggleSavedTrack() {
        val uri = player?.currentMediaItem?.localConfiguration?.uri ?: return
        val updated = favoriteUris.toMutableSet()
        if (!updated.add(uri.toString())) updated.remove(uri.toString())
        favoriteUris = updated
        preferences.edit().putStringSet("saved_tracks", favoriteUris).apply()
        updateSavedButton()
        renderSongs()
    }

    private fun updateSavedButton() {
        val uri = player?.currentMediaItem?.localConfiguration?.uri?.toString()
        saveButton.text = if (uri != null && uri in favoriteUris) "Saved ✓" else "Save track"
        saveButton.isEnabled = uri != null
        saveButton.alpha = if (uri == null) 0.55f else 1f
        shareButton.isEnabled = uri != null
        shareButton.alpha = if (uri == null) 0.55f else 1f
    }

    private fun shareCurrentTrack() {
        val uri = player?.currentMediaItem?.localConfiguration?.uri ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            if (uri.scheme == "content") {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, player?.currentMediaItem?.mediaMetadata?.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, uri.toString())
            }
        }
        startActivity(Intent.createChooser(send, "Share this track"))
    }

    private fun searchYouTubeMusic() {
        val query = search.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) {
            status.text = "Enter a song or artist to search YouTube Music"
            return
        }
        val url = Uri.parse("https://music.youtube.com/search?q=${Uri.encode(query)}")
        startActivity(Intent(Intent.ACTION_VIEW, url))
    }

    private fun selectPalette(option: GroovePalette) {
        palette = option
        preferences.edit().putString("theme", option.name).apply()
        applyPalette()
        renderSongs()
    }

    private fun applyPalette() {
        root.setBackgroundColor(palette.background)
        window.statusBarColor = palette.background
        window.navigationBarColor = palette.background
        themeLabel.text = "10 SKINS  ·  ${palette.name.uppercase()}"
        themeLabel.setTextColor(palette.muted)
        brandTitle.setTextColor(palette.accent)
        headline.setTextColor(palette.text)
        subtitle.setTextColor(palette.muted)
        libraryTitle.setTextColor(palette.text)
        themeHeading.setTextColor(palette.text)
        artworkFallback.setTextColor(palette.accent)
        trackTitle.setTextColor(palette.text)
        trackArtist.setTextColor(palette.muted)
        status.setTextColor(palette.muted)
        artwork.background = rounded(palette.surface, 28f)
        search.setTextColor(palette.text)
        search.setHintTextColor(palette.muted)
        search.background = rounded(palette.surface, 16f)
        themeButtons.forEach { chip ->
            val selected = chip.text == palette.name
            chip.setTextColor(if (selected) palette.background else palette.text)
            chip.background = rounded(if (selected) palette.accent else palette.surface, 20f)
        }
        styledButtons.forEach { (button, accent) -> updateButtonStyle(button, accent) }
    }

    private fun musicButton(label: String, accent: Boolean): Button =
        Button(this).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            setPadding(dp(13), 0, dp(13), 0)
            updateButtonStyle(this, accent)
            styledButtons.add(this to accent)
        }

    private fun updateButtonStyle(button: Button, accent: Boolean) {
        button.setTextColor(if (accent) palette.background else palette.text)
        button.background = rounded(if (accent) palette.accent else palette.surface, 24f)
    }

    private fun buttonParams() = LinearLayout.LayoutParams(
        0,
        dp(48),
        1f
    ).apply {
        leftMargin = dp(4)
        rightMargin = dp(4)
    }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
