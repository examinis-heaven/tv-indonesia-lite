package id.tvku.app

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Point
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var playerView: PlayerView
    private lateinit var osdBanner: LinearLayout
    private lateinit var osdChannelNumber: TextView
    private lateinit var osdChannelName: TextView
    private lateinit var osdStatus: TextView
    private lateinit var dialText: TextView
    private lateinit var touchControls: LinearLayout
    private lateinit var btnChPrev: TextView
    private lateinit var btnChannelList: TextView
    private lateinit var btnChNext: TextView
    private lateinit var gestureDetector: GestureDetector
    private lateinit var channelListPanel: LinearLayout
    private lateinit var listHeader: TextView
    private lateinit var channelListView: ListView

    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var smartMaxW = 1280
    private var smartMaxH = 720
    private var activeResLabel = "AUTO"
    private var channels: List<Channel> = emptyList()
    private var currentIndex = 0
    private var retryCount = 0

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dialBuffer = StringBuilder()

    private val hideOsdRunnable = Runnable {
        osdBanner.visibility = View.GONE
        touchControls.visibility = View.GONE
    }

    private val commitDialRunnable = Runnable {
        val targetNum = dialBuffer.toString().toIntOrNull()
        dialBuffer.clear()
        dialText.visibility = View.GONE
        if (targetNum != null) {
            val idx = channels.indexOfFirst { it.number == targetNum }
            if (idx >= 0) {
                playChannel(idx)
            } else {
                showStatus("CH $targetNum tidak ditemukan")
            }
        }
    }

    private val retryRunnable = Runnable {
        if (channels.isNotEmpty() && retryCount < 4) {
            retryCount++
            startStream(channels[currentIndex])
            showStatus("Menyesuaikan jaringan ($retryCount/4)...")
        } else {
            showStatus("Sinyal lemah — tekan CH+ / CH- untuk ganti")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        hideSystemBars()

        playerView = findViewById(R.id.playerView)
        osdBanner = findViewById(R.id.osdBanner)
        osdChannelNumber = findViewById(R.id.osdChannelNumber)
        osdChannelName = findViewById(R.id.osdChannelName)
        osdStatus = findViewById(R.id.osdStatus)
        dialText = findViewById(R.id.dialText)
        touchControls = findViewById(R.id.touchControls)
        btnChPrev = findViewById(R.id.btnChPrev)
        btnChannelList = findViewById(R.id.btnChannelList)
        btnChNext = findViewById(R.id.btnChNext)
        channelListPanel = findViewById(R.id.channelListPanel)
        listHeader = findViewById(R.id.listHeader)
        channelListView = findViewById(R.id.channelListView)

        setupTouchControls()

        channels = ChannelRepo.loadLocal(this)
        val savedIndex = getPreferences(Context.MODE_PRIVATE).getInt("last_index", 0)
        currentIndex = if (channels.isNotEmpty()) savedIndex.coerceIn(0, channels.lastIndex) else 0

        setupListView()
        initPlayer()

        if (channels.isNotEmpty()) {
            playChannel(currentIndex)
        } else {
            showStatus("Memuat daftar saluran dari GitHub...")
        }

        // Background sync from GitHub Release
        scope.launch {
            val fresh = ChannelRepo.fetchFromGitHub(this@MainActivity)
            if (fresh != null && fresh.isNotEmpty()) {
                val curUrl = channels.getOrNull(currentIndex)?.url
                channels = fresh
                setupListView()
                if (curUrl != null) {
                    val same = channels.indexOfFirst { it.url == curUrl }
                    currentIndex = if (same >= 0) same else 0
                } else {
                    currentIndex = 0
                    playChannel(0)
                }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun detectSmartResolutionLimit() {
        val (dispW, dispH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val p = Point()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(p)
            p.x to p.y
        }
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)

        // Cap resolution to TV's real screen & RAM so 1GB/720p TVs never lag
        val w = maxOf(dispW, dispH).coerceAtLeast(854)
        val h = minOf(dispW, dispH).coerceAtLeast(480)
        if (totalRamMb <= 1200L || h <= 720) {
            smartMaxW = minOf(w, 1280)
            smartMaxH = minOf(h, 720)
        } else if (h <= 1080) {
            smartMaxW = 1920
            smartMaxH = 1080
        } else {
            smartMaxW = w
            smartMaxH = h
        }
    }

    private fun initPlayer() {
        detectSmartResolutionLimit()
        val maxBitrate = if (smartMaxH <= 720) 4_500_000 else 8_500_000
        val bandwidthMeter = DefaultBandwidthMeter.Builder(this)
            .setInitialBitrateEstimate(1_200_000L) // Safe 480p-first start on choppy networks
            .build()

        // ABR: drop quality quickly on weak signal, wait longer before upgrading
        val abrFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 15_000,
            /* maxDurationForQualityDecreaseMs = */ 4_000,
            /* minDurationToRetainAfterDiscardMs = */ 15_000,
            /* bandwidthFraction = */ 0.65f
        )

        val selector = DefaultTrackSelector(this, abrFactory).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(smartMaxW, smartMaxH)
                    .setViewportSize(smartMaxW, smartMaxH, true)
                    .setMaxVideoBitrate(maxBitrate)
                    .setForceLowestBitrate(false)
                    .setExceedVideoConstraintsIfNecessary(true)
                    .setExceedRendererCapabilitiesIfNecessary(true)
            )
        }
        trackSelector = selector

        // Deep 30s–60s buffer tuned for unstable networks (stays slightly behind live for smooth playback)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 3_000,
                /* bufferForPlaybackAfterRebufferMs = */ 6_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // Hold last good frame instead of flashing black during retries/zapping
        playerView.setKeepContentOnPlayerReset(true)

        player = ExoPlayer.Builder(this)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .build().also { p ->
                p.playWhenReady = true
                p.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.height > 0) {
                            activeResLabel = "OTOMATIS • ${videoSize.height}p"
                            if (osdBanner.visibility == View.VISIBLE) {
                                osdStatus.text = activeResLabel
                                osdStatus.visibility = View.VISIBLE
                            }
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> showStatus("Menyesuaikan jaringan... ($activeResLabel)")
                            Player.STATE_READY -> {
                                retryCount = 0
                                handler.removeCallbacks(retryRunnable)
                                osdStatus.text = activeResLabel
                                osdStatus.visibility = View.VISIBLE
                                scheduleHideOsd()
                            }
                            else -> Unit
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        handler.removeCallbacks(retryRunnable)
                        val delayMs = (1000L * (1 shl retryCount.coerceAtMost(2)))
                        handler.postDelayed(retryRunnable, delayMs)
                        showStatus("Menyesuaikan jaringan...")
                    }
                })
                playerView.player = p
            }
    }

    private fun setupTouchControls() {
        btnChPrev.setOnClickListener {
            playChannel(currentIndex - 1)
            touchControls.visibility = View.VISIBLE
            scheduleHideOsd(3500)
        }
        btnChNext.setOnClickListener {
            playChannel(currentIndex + 1)
            touchControls.visibility = View.VISIBLE
            scheduleHideOsd(3500)
        }
        btnChannelList.setOnClickListener {
            touchControls.visibility = View.GONE
            toggleChannelList()
        }

        gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (channelListPanel.visibility == View.VISIBLE) return false
                    val show = touchControls.visibility != View.VISIBLE
                    if (show) {
                        if (channels.isNotEmpty()) {
                            val ch = channels[currentIndex]
                            osdChannelNumber.text = String.format("CH %02d", ch.number)
                            osdChannelName.text = ch.name
                            osdStatus.text = activeResLabel
                            osdStatus.visibility = View.VISIBLE
                        }
                        osdBanner.visibility = View.VISIBLE
                        touchControls.visibility = View.VISIBLE
                        scheduleHideOsd(3500)
                    } else {
                        osdBanner.visibility = View.GONE
                        touchControls.visibility = View.GONE
                    }
                    return true
                }

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    if (channelListPanel.visibility == View.VISIBLE || e1 == null) return false
                    val dy = e2.y - e1.y
                    val dx = e2.x - e1.x
                    if (kotlin.math.abs(dy) > kotlin.math.abs(dx) && kotlin.math.abs(dy) > 90f) {
                        if (dy < 0) playChannel(currentIndex + 1) else playChannel(currentIndex - 1)
                        return true
                    }
                    return false
                }
            }
        )

        playerView.setOnTouchListener { _, event ->
            if (channelListPanel.visibility == View.VISIBLE) false else gestureDetector.onTouchEvent(event)
        }
    }

    private fun setupListView() {
        listHeader.text = "TV Indonesia (${channels.size})"
        val labels = channels.map { String.format("%02d  %s", it.number, it.name) }
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(if (position == currentIndex) Color.parseColor("#00E5BC") else Color.parseColor("#F8FAFC"))
                v.textSize = 17f
                v.setPadding(16, 14, 16, 14)
                return v
            }
        }
        channelListView.adapter = adapter
        channelListView.setOnItemClickListener { _, _, position, _ ->
            channelListPanel.visibility = View.GONE
            playChannel(position)
        }
    }

    private fun playChannel(index: Int) {
        if (channels.isEmpty()) return
        currentIndex = ((index % channels.size) + channels.size) % channels.size
        retryCount = 0
        handler.removeCallbacks(retryRunnable)

        getPreferences(Context.MODE_PRIVATE).edit().putInt("last_index", currentIndex).apply()

        val ch = channels[currentIndex]
        activeResLabel = "AUTO"
        osdChannelNumber.text = String.format("CH %02d", ch.number)
        osdChannelName.text = ch.name
        osdStatus.text = "Memuat..."
        osdStatus.visibility = View.VISIBLE
        osdBanner.visibility = View.VISIBLE
        scheduleHideOsd(5000)

        startStream(ch)
        (channelListView.adapter as? ArrayAdapter<*>)?.notifyDataSetChanged()
    }

    private fun startStream(ch: Channel) {
        val p = player ?: return
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8000)
            .setReadTimeoutMs(10000)
            .setUserAgent(if (ch.userAgent.isNotEmpty()) ch.userAgent else "Mozilla/5.0 (Linux; Android TV) TVKu/1.0")

        if (ch.referer.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(mapOf("Referer" to ch.referer))
        }

        val errorPolicy = DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 5)
        // Intentionally sit ~30s behind live edge so ExoPlayer can cushion future segments smoothly
        val mediaItem = MediaItem.Builder()
            .setUri(ch.url)
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(30_000L)
                    .setMinOffsetMs(10_000L)
                    .setMaxOffsetMs(60_000L)
                    .build()
            )
            .build()
        val source = if (ch.url.contains(".m3u8", ignoreCase = true)) {
            HlsMediaSource.Factory(httpFactory)
                .setLoadErrorHandlingPolicy(errorPolicy)
                .setAllowChunklessPreparation(true)
                .createMediaSource(mediaItem)
        } else {
            DefaultMediaSourceFactory(httpFactory)
                .setLoadErrorHandlingPolicy(errorPolicy)
                .createMediaSource(mediaItem)
        }

        p.setMediaSource(source)
        p.prepare()
        p.playWhenReady = true
    }

    private fun showStatus(msg: String) {
        osdStatus.text = msg
        osdStatus.visibility = View.VISIBLE
        osdBanner.visibility = View.VISIBLE
        scheduleHideOsd(4000)
    }

    private fun scheduleHideOsd(delayMs: Long = 3000) {
        handler.removeCallbacks(hideOsdRunnable)
        handler.postDelayed(hideOsdRunnable, delayMs)
    }

    private fun toggleChannelList() {
        if (channelListPanel.visibility == View.VISIBLE) {
            channelListPanel.visibility = View.GONE
        } else {
            channelListPanel.visibility = View.VISIBLE
            channelListView.setSelection(currentIndex)
            channelListView.requestFocus()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // When channel list is open, let ListView handle Up/Down/Center
        if (channelListPanel.visibility == View.VISIBLE) {
            return when (keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU -> {
                    channelListPanel.visibility = View.GONE
                    true
                }
                else -> super.onKeyDown(keyCode, event)
            }
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                playChannel(currentIndex + 1)
                true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                playChannel(currentIndex - 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_GUIDE -> {
                toggleChannelList()
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_INFO -> {
                if (channels.isNotEmpty()) {
                    val ch = channels[currentIndex]
                    osdChannelNumber.text = String.format("CH %02d", ch.number)
                    osdChannelName.text = ch.name
                    osdBanner.visibility = View.VISIBLE
                    scheduleHideOsd(3000)
                }
                true
            }
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                val digit = keyCode - KeyEvent.KEYCODE_0
                if (dialBuffer.length < 3) dialBuffer.append(digit)
                dialText.text = dialBuffer.toString()
                dialText.visibility = View.VISIBLE
                handler.removeCallbacks(commitDialRunnable)
                handler.postDelayed(commitDialRunnable, 1200)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        player?.playWhenReady = true
    }

    override fun onPause() {
        super.onPause()
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        player?.release()
        player = null
    }
}
