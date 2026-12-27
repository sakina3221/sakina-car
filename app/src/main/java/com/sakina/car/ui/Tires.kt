package com.sakina.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.VehicleState

private const val BAR = 14.5038f
private val TIRE_NAMES = listOf("أمامي يسار", "أمامي يمين", "خلفي يسار", "خلفي يمين")

@Composable
private fun RoundBtn(t: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(40.dp).clip(CircleShape).background(p.panelAlt).border(1.dp, p.border, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** Tyre pressure: from the car when it reports it, otherwise typed in by hand. Warns when a tyre is under the minimum. */
@Composable
fun TirePanel(vm: SakinaViewModel, s: VehicleState) {
    val p = LocalPalette.current
    val cfg by vm.settings.flow.collectAsState()
    val manual = cfg.tireManual.split(",").map { it.trim().toFloatOrNull() }.let { if (it.size == 4) it else List(4) { null } }
    val fromCar = s.tiresPsi != null
    val vals: List<Float?> = s.tiresPsi ?: manual
    val bar = cfg.tireBar
    fun show(psi: Float?) = psi?.let { if (bar) "%.1f".format(it / BAR) else "%.0f".format(it) } ?: "--"
    val unit = if (bar) "bar" else "PSI"
    val stepPsi = if (bar) 0.1f * BAR else 1f
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ضغط الكفرات", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip(if (bar) "الوحدة: bar" else "الوحدة: PSI", null, p.accent, onClick = { vm.update { it.copy(tireBar = !it.tireBar) } })
            }
            Text(if (fromCar) "من حساسات السيارة" else "إدخال يدوي: سيارتك ما ترسل ضغط الكفرات عبر جهاز OBD، اكتب القراءة من شاشة السيارة أو من محطة الهواء.",
                color = p.textDim, fontSize = 13.sp)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0..1) {
                            val i = row * 2 + col
                            val v = vals[i]
                            val low = v != null && v > 0f && v < cfg.tireMinPsi
                            val near = v != null && !low && v < cfg.tireMinPsi + 3
                            val c = when { v == null -> p.textDim; low -> p.bad; near -> p.warn; else -> p.good }
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.10f)).border(1.dp, c.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(TIRE_NAMES[i], color = p.textDim, fontSize = 14.sp)
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(show(v), color = c, fontSize = 38.sp, fontWeight = FontWeight.Black)
                                    Text(unit, color = p.textDim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                                }
                                if (low) Text("منخفض", color = p.bad, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (!fromCar) Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RoundBtn("−") { vm.setTire(i, ((v ?: 32f) - stepPsi)) }
                                    RoundBtn("+") { vm.setTire(i, ((v ?: 32f) + stepPsi)) }
                                }
                            }
                        }
                    }
                }
            }
            val probe by com.sakina.car.data.TpmsProbe.result.collectAsState()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("جرّب القراءة من كمبيوتر السيارة", null, p.accent, onClick = {
                    if (!s.connected) com.sakina.car.data.TpmsProbe.result.value = "وصّل جهاز OBD أول."
                    else if (s.speedKmh > 0) com.sakina.car.data.TpmsProbe.result.value = "وقّف السيارة أول."
                    else { com.sakina.car.data.TpmsProbe.result.value = "جارٍ الفحص…"; com.sakina.car.data.TpmsProbe.request = true }
                })
            }
            if (probe.isNotBlank()) Text(probe, color = p.textDim, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("نبّهني إذا نزل الضغط عن: ${show(cfg.tireMinPsi.toFloat())} $unit", color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                RoundBtn("−") { vm.update { it.copy(tireMinPsi = (it.tireMinPsi - 1).coerceAtLeast(15)) } }
                RoundBtn("+") { vm.update { it.copy(tireMinPsi = (it.tireMinPsi + 1).coerceAtMost(50)) } }
            }
        }
    }
}
