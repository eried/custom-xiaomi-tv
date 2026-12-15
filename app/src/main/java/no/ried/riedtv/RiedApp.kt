package no.ried.riedtv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import okhttp3.OkHttpClient
import no.ried.riedtv.data.apps.AppRepository
import no.ried.riedtv.data.aurora.AuroraRepository
import no.ried.riedtv.data.photos.FolderSource
import no.ried.riedtv.data.photos.CommonsSource
import no.ried.riedtv.data.photos.PhotoRepository
import no.ried.riedtv.data.settings.Prefs
import no.ried.riedtv.data.stremio.StremioApi
import no.ried.riedtv.ui.home.HomeViewModel
import java.io.File
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

const val WAKE_INTRO_AFTER_MS = 5 * 60_000L

/** Process-wide singletons (tiny app, no DI framework). */
class RiedApp : Application(), ImageLoaderFactory {
    @Volatile var simulateOffline = false
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
            // Wikimedia rejects image requests without an identifying User-Agent.
            // Debug-only: `--ez offline true` makes every request fail like having no Wi-Fi (for on-device tests).
            .addInterceptor { chain -> if (BuildConfig.DEBUG && simulateOffline) throw java.io.IOException("simulated offline"); chain.proceed(chain.request()) }
            .addInterceptor { chain -> // keep a User-Agent the caller set (Rotten Tomatoes pages want a browser one)
                if (chain.request().header("User-Agent") != null) chain.proceed(chain.request())
                else chain.proceed(chain.request().newBuilder().header("User-Agent", "riedtv-launcher/0.1 (personal TV launcher)").build()) }
            .build()
    }
    val prefs by lazy { Prefs(this) }
    val apps by lazy { AppRepository(this) }
    /** The box's own debug shell (HDMI inputs, closing apps): one connection for the whole app. */
    val shell by lazy { no.ried.riedtv.data.hdmi.AdbShell(this) }
    val aurora by lazy { AuroraRepository(http) }
    val stremio by lazy { StremioApi(http) }
    val voice by lazy { no.ried.riedtv.service.VoiceCapture(this) }
    val suggest by lazy { no.ried.riedtv.data.suggest.SuggestionRepository(this, http, prefs) }
    /** Last Stremio library the home screen loaded — search opened over another app matches against it too. */
    @Volatile var library: List<no.ried.riedtv.data.stremio.ContinueItem> = emptyList()
    val sounds by lazy { no.ried.riedtv.ui.theme.UiSounds(this) }
    val photos by lazy { PhotoRepository(File(filesDir, "commons.json"), FolderSource(HomeViewModel.folder), fetchCommons = { CommonsSource.fetch(http) }) }

    private var screenOffAt = 0L

    override fun onCreate() {
        super.onCreate()
        kotlinx.coroutines.MainScope().launch { prefs.sounds.collect { sounds.enabled = it } }
        // Turning the TV "on" is usually waking from standby, not a reboot: after ≥5 min with the screen off,
        // waking brings RIEDTV to the front and plays the boot intro.
        val filter = android.content.IntentFilter().apply { addAction(android.content.Intent.ACTION_SCREEN_OFF); addAction(android.content.Intent.ACTION_SCREEN_ON) }
        registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                val now = android.os.SystemClock.elapsedRealtime()
                when (i.action) {
                    android.content.Intent.ACTION_SCREEN_OFF -> screenOffAt = now
                    android.content.Intent.ACTION_SCREEN_ON -> if (screenOffAt > 0 && now - screenOffAt >= WAKE_INTRO_AFTER_MS) {
                        screenOffAt = 0
                        runCatching {
                            startActivity(android.content.Intent(this@RiedApp, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_INTRO, true)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                        }
                    }
                }
            }
        }, filter)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(http)
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(150L * 1024 * 1024).build() }
        .crossfade(350)
        .build()
}
