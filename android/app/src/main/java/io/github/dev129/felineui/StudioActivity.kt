package io.github.dev129.felineui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Feline Studio, like the Windows one: change things on a draft, watch the live preview,
 * then Apply (floating cat, wallpaper, widget, cover all update) or Undo the last Apply.
 */
class StudioActivity : ComponentActivity() {
    private lateinit var draft: CatState
    private var v by mutableIntStateOf(0)
    private var preview: StudioPreview? = null

    /** One-click looks: name, breed, accent, scene, voice, speed. */
    private val looks = listOf(
        arrayOf<Any>("🧡 Cosy Orange", 0, 0, 0, 0, 1),
        arrayOf<Any>("🖤 Midnight Panther", 1, 3, 3, 3, 0),
        arrayOf<Any>("🤍 Snowball", 2, 4, 1, 1, 1),
        arrayOf<Any>("🐾 Street Smart", 7, 2, 2, 0, 2),
        arrayOf<Any>("💙 Royal Siamese", 5, 3, 2, 1, 0),
        arrayOf<Any>("🎩 Tuxedo Party", 6, 1, 1, 2, 2),
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Sfx.init(this)
        if (b == null) CatState.copyLook(this, CatState.MAIN, CatState.DRAFT)   // start from what is applied now
        draft = CatState(this, CatState.DRAFT)
        setContent { Screen() }
    }

    private fun changed() { v++; preview?.refresh() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun apply() {
        val wasDark = Look.dark(this)
        CatState.copyLook(this, CatState.MAIN, CatState.UNDO)
        getSharedPreferences(CatState.UNDO, MODE_PRIVATE).edit().putBoolean("has", true).commit()
        CatState.copyLook(this, CatState.DRAFT, CatState.MAIN)
        CatWidget.updateAll(this)
        Sfx.purr(this)
        toast("Purr-fect! Your new look is on 🐾")
        if (Look.dark(this) != wasDark) recreate() else changed()
    }

    private fun undo() {
        if (!CatState.hasUndo(this)) { toast("Nothing to undo yet."); return }
        CatState.copyLook(this, CatState.UNDO, CatState.MAIN)
        CatState.copyLook(this, CatState.UNDO, CatState.DRAFT)
        getSharedPreferences(CatState.UNDO, MODE_PRIVATE).edit().putBoolean("has", false).commit()
        CatWidget.updateAll(this)
        toast("Back to how I looked before 🐾")
        changed()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun Screen() {
        val t = v
        // the Studio shows the colours of the draft, so you see the new colour right away
        val dark = Look.dark(this, CatState(this))
        SideEffect {
            enableEdgeToEdge(
                statusBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
                navigationBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
            )
        }
        FelineTheme(dark, draft.accent()) {
            val cs = MaterialTheme.colorScheme
            val paw = if (dark) Color(0x14FFFFFF) else Color(0x14C9651E)
            val bars = WindowInsets.systemBars.asPaddingValues()
            Column(Modifier.fillMaxSize().background(cs.background).drawBehind { paws(paw) }.padding(top = bars.calculateTopPadding())) {
                Text("✨ Feline Studio", Modifier.padding(start = 18.dp, top = 10.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = cs.onSurface)
                Card(shape = MaterialTheme.shapes.large, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(190.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLowest)) {
                    AndroidView(factory = { c -> StudioPreview(c, draft).also { preview = it } }, modifier = Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(24.dp)))
                }
                Text("Live preview: tap the cat, or tap where it should run", Modifier.fillMaxWidth().padding(top = 4.dp),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)

                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        FelineCard("🪄 One-click looks", "A whole new cat in one tap. You can still change each part below.") {
                            Chips(looks.map { it[0] as String }, { i ->
                                val lk = looks[i]
                                draft.breed() == lk[1] && draft.accentIndex() == lk[2] && draft.scene() == lk[3]
                            }, t) { i ->
                                val lk = looks[i]
                                draft.setBreed(lk[1] as Int); draft.setAccent(lk[2] as Int); draft.setScene(lk[3] as Int)
                                draft.setVoice(lk[4] as Int); draft.setSpeed(lk[5] as Int)
                            }
                        }
                    }
                    item {
                        FelineCard("🐱 Breed and style", null) {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                listOf("👾  Pixel cat", "🐱  Smooth 2D").forEachIndexed { i, label ->
                                    SegmentedButton(selected = t >= 0 && draft.catStyle() == i, onClick = { draft.setCatStyle(i); changed() },
                                        shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                                }
                            }
                            LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CatArt.BREEDS.size) { i ->
                                    val sel = t >= 0 && draft.breed() == i
                                    val bmp = remember(i, dark) {
                                        CatArt.frames(i, false, dark)[CatArt.SIT * 2].asImageBitmap()
                                    }
                                    Surface(shape = RoundedCornerShape(18.dp), color = cs.secondaryContainer,
                                        border = if (sel) BorderStroke(3.dp, cs.primary) else null,
                                        modifier = Modifier.clickable { draft.setBreed(i); changed() }) {
                                        Column(Modifier.padding(8.dp).width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Image(bmp, CatArt.BREEDS[i].name, Modifier.size(72.dp, 68.dp), filterQuality = FilterQuality.None)
                                            Text(CatArt.BREEDS[i].name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = cs.onSecondaryContainer)
                                        }
                                    }
                                }
                            }
                            Label("Size")
                            Chips(listOf("Small", "Medium", "Large"), { i -> draft.size() == i + 2 }, t) { i -> draft.setSize(i + 2) }
                        }
                    }
                    item {
                        FelineCard("🎨 Colours", "The colour of buttons and highlights in the app.") {
                            LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(CatState.ACCENTS.size) { i ->
                                    val sel = t >= 0 && draft.accentIndex() == i
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(if (sel) 46.dp else 40.dp).clip(CircleShape).background(Color(CatState.ACCENTS[i]))
                                            .clickable { draft.setAccent(i); changed() }, contentAlignment = Alignment.Center) {
                                            if (sel) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        Text(CatState.ACCENT_NAMES[i], style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                    }
                                }
                            }
                            Label("Light or dark")
                            Chips(listOf("📱 Like my phone", "☀️ Light", "🌙 Dark"), { i -> draft.look() == i }, t) { i -> draft.setLook(i) }
                        }
                    }
                    item {
                        FelineCard("🏡 Wallpaper scene", "For the cat live wallpaper and this preview.") {
                            Chips(listOf("🌗 Match light/dark", "🌤️ Day", "🌇 Sunset", "🌙 Night"), { i -> draft.scene() == i }, t) { i -> draft.setScene(i) }
                            Toggle("🎄 Christmas hat and snow (18 – 25 Dec)", t >= 0 && draft.christmasOn()) { draft.setChristmasOn(it) }
                            Toggle("🎆 New Year party hat, fireworks and confetti (26 Dec – 5 Jan)", t >= 0 && draft.newYearOn()) { draft.setNewYearOn(it) }
                        }
                    }
                    item {
                        FelineCard("🔊 Sounds", "Real cat recordings. Tap a voice to hear it.") {
                            Chips(listOf("🎲 Mix", "😺 Siamese", "🐈 British", "🐾 Little mrrp"), { i -> draft.voice() == i }, t) { i ->
                                draft.setVoice(i); if (draft.sounds()) Sfx.preview(this@StudioActivity, i)
                            }
                            Toggle("Meow sounds (quiet when your phone is on silent)", t >= 0 && draft.sounds()) { draft.setSounds(it) }
                            Toggle("Purr vibration", t >= 0 && draft.haptics()) { draft.setHaptics(it) }
                        }
                    }
                    item {
                        FelineCard("🏃 How lively I am", null) {
                            Chips(listOf("😴 Calm", "🙂 Normal", "⚡ Playful"), { i -> draft.speed() == i }, t) { i -> draft.setSpeed(i) }
                            Toggle("Walk around by myself (off = I stay where you put me)", t >= 0 && draft.roam()) { draft.setRoam(it) }
                        }
                    }
                    item {
                        TextButton(onClick = {
                            draft.prefs().edit().clear().putBoolean("sounds", true).commit()
                            toast("Original look in the preview. Tap Apply to keep it.")
                            changed()
                        }, modifier = Modifier.fillMaxWidth()) { Text("↺  Back to the original look") }
                    }
                }

                // Apply / Undo bar
                Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + bars.calculateBottomPadding()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { undo() }, enabled = t >= 0 && CatState.hasUndo(this@StudioActivity),
                            shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).height(52.dp)) { Text("↩  Undo") }
                        Button(onClick = { apply() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1.4f).height(52.dp)) {
                            Text("✓  Apply", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Label(s: String) {
        Text(s, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    @Composable
    private fun Chips(labels: List<String>, selected: (Int) -> Boolean, t: Int, pick: (Int) -> Unit) {
        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(labels.size) { i ->
                FilterChip(selected = t >= 0 && selected(i), onClick = { pick(i); changed() }, label = { Text(labels[i]) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ))
            }
        }
    }

    @Composable
    private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Switch(checked = on, onCheckedChange = { set(it); changed() })
        }
    }
}
