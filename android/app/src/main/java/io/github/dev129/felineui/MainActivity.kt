package io.github.dev129.felineui

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** One cosy screen in Material 3 Expressive: the cat says hi, then rounded cards for everything it can do. */
class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_START = "start_cat" }

    private lateinit var state: CatState
    private var tick by mutableIntStateOf(0)
    private var wantStart = false
    private var bubble by mutableStateOf("")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        state = CatState(this)
        Sfx.init(this)
        setContent { Screen() }
        handle(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }

    private fun handle(i: Intent?) {
        if (i != null && i.getBooleanExtra(EXTRA_START, false)) { i.removeExtra(EXTRA_START); startFloating(true) }
    }

    override fun onResume() {
        super.onResume()
        if (wantStart && Settings.canDrawOverlays(this)) { wantStart = false; startFloating(false) }
        if (state.chargeCover() && !ChargeWatchService.running) ChargeWatchService.start(this)
        bubble = ""
        tick++
        CatWidget.updateAll(this)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    private fun askOverlay() {
        toast("Allow \"Display over other apps\" for Feline UI, then come back to me.")
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun startFloating(ask: Boolean) {
        askNotifications()
        if (!Settings.canDrawOverlays(this)) {
            if (!ask) return
            wantStart = true
            askOverlay()
            return
        }
        CatOverlayService.start(this)
        window.decorView.postDelayed({ tick++ }, 400)
    }

    private fun batteryAwake(): Boolean = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true

    @SuppressLint("BatteryLife")
    private fun askBattery() {
        try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        catch (e: ActivityNotFoundException) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun battery(): Pair<Int, Boolean> {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1 to false
        val lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return (if (lvl < 0) -1 else lvl * 100 / maxOf(1, sc)) to (b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    private fun setWallpaper() {
        val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, CatWallpaperService::class.java))
        try { startActivity(i) } catch (e: ActivityNotFoundException) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); toast("Pick \"Feline cat wallpaper\".") }
            catch (e2: ActivityNotFoundException) { toast("This phone doesn't support live wallpapers.") }
        }
    }

    private fun version(): String = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: PackageManager.NameNotFoundException) { "" }

    private fun idleLine(): String = when {
        state.hungry() -> "Meow… my tummy is rumbling. Feed me? 🐟"
        state.bored() -> "Play with me? I love the laser dot! 🔴"
        CatState.isNight() -> "Zzz… it's late and I'm cosy. Tap me to wake me 💤"
        state.christmas() -> "Meowy Christmas! Tap me for a purr 🎄"
        state.newYear() -> CatState.newYearLine(CatState.today()) + " Tap me for a purr"
        else -> "Hi! I'm so happy you're here. Tap me 🐾"
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun Screen() {
        val t = tick
        val dark = Look.dark(this, state)
        val accent = state.accent()
        SideEffect {
            enableEdgeToEdge(
                statusBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
                navigationBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
            )
        }
        FelineTheme(dark, accent) {
            val cs = MaterialTheme.colorScheme
            val paw = if (dark) Color(0x14FFFFFF) else Color(0x14C9651E)
            var stage by remember { mutableStateOf<CatStageView?>(null) }
            var about by remember { mutableStateOf(false) }
            val (pct, plugged) = remember(t) { battery() }
            Box(Modifier.fillMaxSize().background(cs.background).drawBehind { paws(paw) }) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp,
                        top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + 12.dp,
                        bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // ---- hero: the cat says hi
                    item {
                        val top = if (dark) Color(0xFF3B2F63) else Color(0xFFFFD2AE)
                        val bottom = if (dark) Color(0xFF1E1B3A) else Color(0xFFFFEBD8)
                        Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
                            Column(
                                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(top, bottom))).padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("Feline UI 🐾", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = cs.onSurface)
                                Surface(shape = RoundedCornerShape(22.dp), color = if (dark) Color(0xFF3B3150) else Color.White, modifier = Modifier.padding(top = 12.dp).animateContentSize()) {
                                    Text(bubble.ifEmpty { idleLine() }, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), textAlign = TextAlign.Center, color = cs.onSurface)
                                }
                                AndroidView(
                                    factory = { c -> CatStageView(c).also { v -> stage = v; v.onPet = { bubble = "Meow! 💕 Thank you for the pets" } } },
                                    update = { v -> v.reload(dark) },
                                    modifier = Modifier.padding(top = 6.dp).size(200.dp, 170.dp),
                                )
                                Surface(shape = RoundedCornerShape(50), color = if (dark) Color(0xFF4A3D63) else Color(0xFFFFF4E6)) {
                                    Text("Mood: " + state.mood(), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), fontWeight = FontWeight.SemiBold, color = cs.onSecondaryContainer)
                                }
                                if (pct >= 0) {
                                    Spacer(Modifier.height(12.dp))
                                    Text((if (plugged) "⚡ " else "") + "Energy $pct%", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                                    LinearWavyProgressIndicator(
                                        progress = { pct / 100f },
                                        modifier = Modifier.padding(top = 6.dp).width(220.dp),
                                        color = Color(CatState.batteryColor(pct)),   // 0-20 red, 21-80 yellow, 81-100 green
                                        trackColor = Color(CatState.batteryColor(pct)).copy(alpha = 0.22f),
                                    )
                                }
                            }
                        }
                    }

                    // ---- charging cover
                    item {
                        FelineCard("🔌 Charging Cover", "Plug in your charger and I come to your screen to eat, even from the lock screen or Always On Display. Your battery is my energy, and I nap when I'm full.", highlight = true) {
                            val on = t >= 0 && state.chargeCover()
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Open me when you plug in", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                                Switch(checked = on, onCheckedChange = { v ->
                                    if (v) askNotifications()
                                    ChargeWatchService.set(this@MainActivity, v)
                                    if (v && !Settings.canDrawOverlays(this@MainActivity)) askOverlay()
                                    tick++
                                })
                            }
                            if (on && !Settings.canDrawOverlays(this@MainActivity))
                                FilledTonalButton(onClick = { askOverlay() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Allow me over the lock screen") }
                            if (on && !batteryAwake()) {
                                Text("Samsung and some phones put apps to sleep. Let me stay awake so I hear the charger:", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                FilledTonalButton(onClick = { askBattery() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("🔋  Keep me awake") }
                            }
                            Button(onClick = { startActivity(Intent(this@MainActivity, CoverActivity::class.java)) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("😴  Cat Cover now") }
                            TextButton(onClick = {
                                try { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)); toast("Optional: pick \"Feline Cat Cover\" as the screen saver too.") }
                                catch (e: ActivityNotFoundException) { toast("This phone hides the screen saver setting. Charging Cover works without it.") }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Screen saver settings") }
                        }
                    }

                    // ---- how I look
                    item {
                        FelineCard("✏️ How I look", "Crisp pixel cat, or a soft, smooth 2D cat. Everywhere: floating cat, wallpaper and covers.") {
                            val style = if (t >= 0) state.catStyle() else 0
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                listOf("👾  Pixel cat", "🐱  Smooth 2D").forEachIndexed { i, label ->
                                    SegmentedButton(selected = style == i, onClick = {
                                        state.setCatStyle(i); CatWidget.updateAll(this@MainActivity); tick++
                                    }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                                }
                            }
                        }
                    }

                    // ---- me and you
                    item {
                        FelineCard("🐾 Me and you", "I walk along the bottom of your screen, over any app. Tap me and I'll meow.") {
                            val running = t >= 0 && CatOverlayService.running
                            Button(onClick = {
                                if (CatOverlayService.running) { CatOverlayService.stop(this@MainActivity); window.decorView.postDelayed({ tick++ }, 300) }
                                else startFloating(true)
                            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                Text(if (running) "🙈  Hide me for now" else "🐈  Let me roam your screen")
                            }
                            FilledTonalButton(onClick = {
                                state.feed(); Sfx.purr(this@MainActivity); CatWidget.updateAll(this@MainActivity)
                                bubble = "Yum yum! Purrrr… 🐟"; stage?.eat(2600); tick++
                            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🐟  Feed me") }
                            OutlinedButton(onClick = { startActivity(Intent(this@MainActivity, GameActivity::class.java)) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🔴  Play Laser Dot with me") }
                        }
                    }

                    // ---- home screen
                    item {
                        FelineCard("🏡 Your home screen", "Let me live on your wallpaper, or keep me in a widget.") {
                            Button(onClick = { setWallpaper() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("🖼️  Set me as live wallpaper") }
                            Text("Widget: long-press your home screen > Widgets > Feline UI.\nQuick tile: pull down twice > edit (pencil) > drag \"Feline cat\" in.",
                                Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }

                    // ---- studio
                    item {
                        FelineCard("🎨 Feline Studio", "Pick my breed, colours, voice, wallpaper scene and how lively I am, with a live preview.") {
                            Button(onClick = { startActivity(Intent(this@MainActivity, StudioActivity::class.java)) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("✨  Open Feline Studio") }
                        }
                    }

                    item {
                        TextButton(onClick = { about = true }, modifier = Modifier.fillMaxWidth()) { Text("💛  About me and credits") }
                    }
                }
            }
            if (about) AlertDialog(
                onDismissRequest = { about = false },
                confirmButton = { TextButton(onClick = { about = false }) { Text("Purr-fect") } },
                title = { Text("Feline UI for Android " + version()) },
                text = {
                    Text("Free and open source (AGPL-3.0): github.com/dev129/feline-ui\n\n" +
                        "Nothing leaves your phone: no internet permission, no tracking.\n\n" +
                        "Cat sounds: Siamese meow by freemaster2 (CC0); British Shorthair meows by PantheraLeo1359531 (CC BY 4.0); " +
                        "short meow by Tsester (CC0); purr of \"Whiskers\" by Adam Cuerden (public domain). All from Wikimedia Commons, trimmed and normalised.\n\n" +
                        "Pixel and smooth cats: original art made for Feline UI. Made with love for every cat person. 🐾")
                },
            )
        }
    }
}

/** A rounded card with a title and a line, used on every screen. */
@Composable
fun FelineCard(title: String, line: String?, highlight: Boolean = false, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = if (highlight) cs.primaryContainer else cs.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = if (highlight) 0.dp else 1.dp),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (highlight) cs.onPrimaryContainer else cs.onSurface)
            if (line != null) Text(line, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = if (highlight) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant)
            content()
        }
    }
}

/** Soft paw prints scattered over the background. */
fun DrawScope.paws(c: Color) {
    val step = 120.dp.toPx()
    var row = 0
    var y = 40.dp.toPx()
    while (y < size.height) {
        var x = (if (row % 2 == 0) 30 else 90).dp.toPx()
        while (x < size.width) {
            val deg = if (row % 2 == 0) -20f else 18f
            val s = 7.dp.toPx()
            rotate(deg, Offset(x, y)) {
                drawOval(c, Offset(x - s * 1.4f, y - s * 0.9f), Size(s * 2.8f, s * 2.2f))
                drawCircle(c, s * 0.55f, Offset(x - s * 1.6f, y - s * 1.9f))
                drawCircle(c, s * 0.6f, Offset(x - s * 0.55f, y - s * 2.6f))
                drawCircle(c, s * 0.6f, Offset(x + s * 0.55f, y - s * 2.6f))
                drawCircle(c, s * 0.55f, Offset(x + s * 1.6f, y - s * 1.9f))
            }
            x += step
        }
        y += step * 0.8f
        row++
    }
}

