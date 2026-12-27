package com.sakina.car.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sakina.car.SakinaViewModel
import java.util.Locale

object VoiceGate { @Volatile var paused = false }

/** Always-listening helper: say "سكينة" (or "مرحبا سكينة") followed by a question. Works while the app is open. */
class VoiceAgent(private val ctx: android.content.Context, private val vm: SakinaViewModel, private val go: (Screen) -> Unit) {
    private val h = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var running = false
    private var speaking = false
    private var followUntil = 0L
    var card by mutableStateOf("")
    var listening by mutableStateOf(false)

    fun start() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) return
        running = true
        if (tts == null) tts = TextToSpeech(ctx) { r ->
            if (r == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar"); ttsReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { h.post { speaking = false; schedule(500) } }
                    @Deprecated("x") override fun onError(id: String?) { h.post { speaking = false; schedule(500) } }
                })
            }
        }
        schedule(300)
    }

    fun stop() {
        running = false; listening = false
        h.removeCallbacksAndMessages(null)
        try { rec?.destroy() } catch (_: Throwable) {}
        rec = null
        try { tts?.stop(); tts?.shutdown() } catch (_: Throwable) {}
        tts = null; ttsReady = false; speaking = false
    }

    private fun schedule(ms: Long) { h.removeCallbacks(loop); if (running) h.postDelayed(loop, ms) }
    private val loop = Runnable { listen() }

    private fun listen() {
        if (!running) return
        if (speaking || VoiceGate.paused || !vm.settings.flow.value.voiceAlways) { schedule(1500); return }
        try { rec?.destroy() } catch (_: Throwable) {}
        val r = SpeechRecognizer.createSpeechRecognizer(ctx); rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                val busy = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER
                schedule(if (busy) 4000 else 400)
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
                handle(list)
                if (!speaking) schedule(300)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        try { r.startListening(i) } catch (_: Throwable) { schedule(3000) }
    }

    private val wakeWords = listOf("سكينه", "سكينا", "سكينت", "sakina", "sakeena", "سكينة")

    private fun handle(list: List<String>) {
        val now = System.currentTimeMillis()
        for (raw in list) {
            val t = norm(raw)
            if (t.isBlank()) continue
            var idx = -1; var len = 0
            for (w in wakeWords) { val k = t.indexOf(norm(w)); if (k >= 0 && (idx < 0 || k < idx)) { idx = k; len = norm(w).length } }
            if (idx >= 0) {
                val rest = t.substring(idx + len).replace("يا ", "").trim()
                reply(if (rest.isBlank() || rest in listOf("مرحبا", "هلا")) null else rest, raw)
                return
            }
        }
        if (now < followUntil) {
            val raw = list.firstOrNull { it.isNotBlank() } ?: return
            reply(norm(raw), raw)
        }
    }

    private fun reply(cmd: String?, heard: String) {
        followUntil = System.currentTimeMillis() + 8000
        val text = when {
            cmd == null -> "هلا، تفضل"
            cmd.contains("السلام") -> "وعليكم السلام ورحمة الله"
            cmd.contains("شكرا") || cmd.contains("يعطيك") -> "العفو، في خدمتك"
            cmd.contains("مرحبا") || cmd.contains("هلا") -> "هلا والله، تفضل"
            cmd.contains("كيف حالك") || cmd.contains("شلونك") || cmd.contains("اخبارك") -> "الحمد لله تمام، وش تحتاج؟"
            else -> answer(cmd, vm, go, ctx)
        }
        card = text
        h.removeCallbacks(clear); h.postDelayed(clear, 9000)
        speak(text)
    }

    private val clear = Runnable { card = "" }

    private fun speak(text: String) {
        if (!ttsReady) return
        speaking = true
        try { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sk") } catch (_: Throwable) { speaking = false }
        h.postDelayed({ if (speaking) { speaking = false; schedule(300) } }, 15000)
    }
}

/** Starts the always-listening assistant while the app is on screen, and shows the answer in a small card. */
@Composable
fun HandsFreeVoice(vm: SakinaViewModel, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    val agent = remember { VoiceAgent(ctx, vm, go) }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(cfg.voiceAlways) { if (cfg.voiceAlways && !granted) ask.launch(Manifest.permission.RECORD_AUDIO) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, granted, cfg.voiceAlways) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && granted && cfg.voiceAlways) agent.start()
            if (e == Lifecycle.Event.ON_PAUSE) agent.stop()
        }
        owner.lifecycle.addObserver(obs)
        if (granted && cfg.voiceAlways && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) agent.start()
        if (!cfg.voiceAlways) agent.stop()
        onDispose { owner.lifecycle.removeObserver(obs); agent.stop() }
    }

    val p = LocalPalette.current
    if (agent.card.isNotBlank()) {
        Box(Modifier.fillMaxSize().padding(bottom = 110.dp), contentAlignment = Alignment.BottomCenter) {
            Row(
                Modifier.clip(RoundedCornerShape(22.dp)).background(p.panel).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.Mic, null, tint = p.accent)
                Text(agent.card, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
