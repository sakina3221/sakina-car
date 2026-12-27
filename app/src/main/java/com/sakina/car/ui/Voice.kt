package com.sakina.car.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.Launcher
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.PrayerCalc
import java.util.Locale

internal fun norm(s: String) = s.replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ة", "ه").replace("ى", "ي").lowercase().trim()

/** Answers simple questions about the car and opens sections. Returns the answer text (also spoken). */
internal fun answer(raw: String, vm: SakinaViewModel, go: (Screen) -> Unit, ctx: android.content.Context): String {
    val t = norm(raw)
    val s = vm.state.value
    val cfg = vm.settings.flow.value
    fun has(vararg w: String) = w.any { t.contains(norm(it)) }
    val off = "هذي المعلومة غير متوفرة الآن، تأكد أن السيارة متصلة"
    return when {
        has("افتح", "شغل", "روح") && has("خريط") -> { Launcher.openMaps(ctx); "تمام، أفتح الخرائط" }
        has("افتح", "شغل") && has("موسيق", "اغاني", "اغنيه") -> { Launcher.music(ctx); "تمام، أفتح الموسيقى" }
        has("افتح", "شغل") && has("راديو") -> { go(Screen.RADIO); "تمام، أفتح الراديو" }
        has("افتح", "شغل") && has("سفر") -> { go(Screen.LONGTRIP); "تمام، أفتح السفر الطويل" }
        has("افتح") && has("ساهر") -> { go(Screen.SAHER); "تمام، أفتح ساهر" }
        has("افتح") && has("عداد") -> { go(Screen.GAUGES); "تمام، أفتح العداد" }
        has("افتح") && has("حاله") -> { go(Screen.STATUS); "تمام، أفتح حالة السيارة" }
        has("حراره") && has("محرك", "ماء", "مكينه") || (has("حراره") && !has("خارج", "طقس", "جو")) -> s.coolantC?.let { "حرارة المحرك $it درجة" } ?: off
        has("سرعه", "سرعتي") -> "سرعتك ${s.speedKmh} كيلومتر في الساعة"
        has("بنزين", "وقود", "خزان") -> s.fuelPct?.let { "الوقود $it بالمئة" } ?: off
        has("بطاريه", "فولت", "كهرباء") -> (s.batteryV ?: s.ecuV)?.let { "جهد البطارية ${"%.1f".format(Locale.US, it)} فولت" } ?: off
        has("زيت") -> {
            val odo = vm.trips.value.odo
            val left = cfg.oilLastKm + cfg.oilInterval - odo
            if (cfg.oilLastKm <= 0f) "ما سجلت لي آخر تغيير للزيت. سجّله من الإعدادات"
            else if (left >= 0) "باقي ${left.toInt()} كيلومتر على تغيير الزيت" else "تأخرت عن تغيير الزيت ${(-left).toInt()} كيلومتر"
        }
        has("صلا", "اذان") -> vm.nextPrayer(cfg.cityId).let { n -> "الصلاة القادمة ${n.prayer.ar} الساعة ${PrayerCalc.formatTime(n.timeHours)}، بعد ${n.minutesLeft / 60} ساعة و ${n.minutesLeft % 60} دقيقة" }
        has("طقس", "جو", "حراره") -> vm.weather.now.value?.let { w -> "الجو ${w.text} ودرجة الحرارة ${w.tempC}" + (w.warning?.let { "، تنبيه: $it" } ?: "") } ?: "ما وصلتني بيانات الطقس بعد، تأكد من الإنترنت"
        has("ساعه", "وقت") -> vm.now.value.let { n -> val h = if (n.hour % 12 == 0) 12 else n.hour % 12; "الساعة $h و ${n.minute} دقيقة" }
        else -> "ما فهمت. جرّب: كم الحرارة، كم السرعة، كم البنزين، متى الزيت، الصلاة القادمة، الجو، افتح الخرائط"
    }
}

@Composable
fun VoiceDialog(vm: SakinaViewModel, go: (Screen) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var status by remember { mutableStateOf("اضغط المايك وتكلم") }
    var heard by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val ok = remember { SpeechRecognizer.isRecognitionAvailable(ctx) }
    val tts = remember { arrayOfNulls<TextToSpeech>(1) }
    var ttsReady by remember { mutableStateOf(false) }
    val rec = remember { arrayOfNulls<SpeechRecognizer>(1) }

    DisposableEffect(Unit) {
        VoiceGate.paused = true
        tts[0] = TextToSpeech(ctx) { r -> if (r == TextToSpeech.SUCCESS) { tts[0]?.language = Locale("ar"); ttsReady = true } }
        onDispose { VoiceGate.paused = false; try { rec[0]?.destroy() } catch (_: Throwable) {}; try { tts[0]?.shutdown() } catch (_: Throwable) {} }
    }

    fun listen() {
        if (!ok) { status = "خدمة التعرف على الصوت غير موجودة في هذا الجهاز"; return }
        try { rec[0]?.destroy() } catch (_: Throwable) {}
        val r = SpeechRecognizer.createSpeechRecognizer(ctx); rec[0] = r
        r.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true; status = "أسمعك…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false; status = "أعالج كلامك…" }
            override fun onError(error: Int) { listening = false; status = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "ما سمعت شي، حاول مرة ثانية" else "تعذر التعرف على الصوت (تحتاج إنترنت غالباً)، حاول مرة ثانية" }
            override fun onResults(results: Bundle?) {
                listening = false
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                heard = t
                if (t.isBlank()) { status = "ما سمعت شي، حاول مرة ثانية"; return }
                reply = answer(t, vm, go, ctx); status = "اضغط المايك لسؤال ثاني"
                if (ttsReady) tts[0]?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "ans")
            }
            override fun onPartialResults(partialResults: Bundle?) { partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { heard = it } }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { g -> if (g) listen() else status = "لازم تسمح للتطبيق باستخدام المايك" }
    fun start() { if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen() else perm.launch(Manifest.permission.RECORD_AUDIO) }
    LaunchedEffect(Unit) { start() }

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.panel,
        title = { Text("اسألني", color = p.text) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(if (listening) p.bad else p.accent).clickable { start() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
                Text(status, color = p.textDim, fontSize = 14.sp)
                if (heard.isNotBlank()) Text("«$heard»", color = p.text, fontSize = 18.sp)
                if (reply.isNotBlank()) Text(reply, color = p.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("إغلاق", color = p.accent) } }
    )
}
