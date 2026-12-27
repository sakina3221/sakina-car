package com.sakina.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.data.Radio
import com.sakina.car.data.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RadioScreen(back: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf("sa") }
    var list by remember { mutableStateOf<List<Station>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var online by remember { mutableStateOf(true) }
    var q by remember { mutableStateOf("") }
    val cur by Radio.current.collectAsState()
    val st by Radio.state.collectAsState()

    LaunchedEffect(tab) {
        loading = true
        val r = withContext(Dispatchers.IO) { Radio.load(ctx, tab) }
        list = r.first; online = r.second; loading = false
    }
    val shown = remember(list, q) { if (q.isBlank()) list else list.filter { it.name.contains(q, true) || it.tags.contains(q, true) } }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("الراديو", back)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("sa" to "محطات سعودية", "quran" to "القرآن الكريم").forEach { (k, l) ->
                val sel = tab == k
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.accent else p.panel).border(1.dp, p.border, RoundedCornerShape(50)).clickable { tab = k }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(l, color = if (sel) Color.White else p.textDim, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("ابحث عن محطة", color = p.textDim) },
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.border, cursorColor = p.accent))
        }
        if (!loading && !online) Text(if (list.isEmpty()) "ما قدرت أحمّل المحطات. تأكد من الإنترنت." else "لا يوجد اتصال بالإنترنت: هذي آخر قائمة محفوظة.", color = p.warn, fontSize = 13.sp)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (loading) Text("جاري تحميل المحطات…", color = p.textDim, fontSize = 18.sp, modifier = Modifier.align(Alignment.Center))
            else if (shown.isEmpty()) Text(if (list.isEmpty()) "لا توجد محطات" else "لا توجد نتائج", color = p.textDim, fontSize = 18.sp, modifier = Modifier.align(Alignment.Center))
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown) { s ->
                    val playing = cur?.url == s.url && st != "idle"
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (playing) p.accent.copy(alpha = 0.18f) else p.panel)
                        .border(1.dp, if (playing) p.accent else p.border, RoundedCornerShape(16.dp)).clickable { if (playing) Radio.stop() else Radio.play(s) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(p.panelAlt), contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, tint = if (playing) p.accent else p.text)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (s.tags.isNotBlank()) Text(s.tags.split(",").take(3).joinToString(" • "), color = p.textDim, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        // now playing bar
        if (cur != null) Panel(Modifier.fillMaxWidth().height(76.dp), shape = RoundedCornerShape(22.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Radio, null, tint = p.accent, modifier = Modifier.size(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(cur?.name ?: "", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(when (st) { "loading" -> "جاري الاتصال…"; "playing" -> "يعمل الآن"; "error" -> "تعذر تشغيل هذي المحطة، جرّب غيرها"; else -> "متوقف" },
                        color = if (st == "error") p.bad else p.textDim, fontSize = 13.sp)
                }
                Box(Modifier.size(52.dp).clip(CircleShape).background(p.accent).clickable { Radio.stop() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
