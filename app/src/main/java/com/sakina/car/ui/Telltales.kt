package com.sakina.car.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.data.Dtc
import com.sakina.car.data.FaultSystem
import com.sakina.car.data.system

/** A simple engine silhouette (the "check engine" light). */
val EngineIcon: ImageVector by lazy {
    ImageVector.Builder("engine", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3f, 10f); verticalLineTo(15f)
            moveTo(3f, 12.5f); horizontalLineTo(6f)
            moveTo(6f, 9f); horizontalLineTo(8.5f); lineTo(9.5f, 7f); horizontalLineTo(14f); lineTo(15f, 9f)
            horizontalLineTo(17f); lineTo(19f, 11f); horizontalLineTo(21f); verticalLineTo(16f); horizontalLineTo(19f)
            lineTo(17f, 18f); horizontalLineTo(8.5f); lineTo(6f, 15.5f); close()
            moveTo(10.5f, 4.5f); horizontalLineTo(13f)
        }
    }.build()
}

/** Colour of the warning light for a fault group. */
@Composable
fun faultColor(sys: FaultSystem): Color {
    val p = LocalPalette.current
    return when (sys) {
        FaultSystem.ENGINE, FaultSystem.ABS, FaultSystem.TRANSMISSION, FaultSystem.NETWORK, FaultSystem.OTHER -> p.warn
        FaultSystem.AIRBAG, FaultSystem.OIL, FaultSystem.BATTERY -> p.bad
    }
}

/** One warning light: engine icon, ABS ring, SRS ring ... */
@Composable
fun Telltale(sys: FaultSystem, size: Dp = 46.dp, modifier: Modifier = Modifier) {
    val c = faultColor(sys)
    val ring = Modifier.size(size).border(2.dp, c, CircleShape)
    when (sys) {
        FaultSystem.ENGINE -> Icon(EngineIcon, sys.ar, tint = c, modifier = modifier.size(size))
        FaultSystem.OIL -> Icon(Icons.Rounded.Opacity, sys.ar, tint = c, modifier = modifier.size(size))
        FaultSystem.BATTERY -> Icon(Icons.Rounded.BatteryAlert, sys.ar, tint = c, modifier = modifier.size(size))
        FaultSystem.NETWORK -> Icon(Icons.Rounded.SyncProblem, sys.ar, tint = c, modifier = modifier.size(size))
        FaultSystem.OTHER -> Icon(Icons.Rounded.Warning, sys.ar, tint = c, modifier = modifier.size(size))
        FaultSystem.ABS -> Box(modifier.then(ring), contentAlignment = Alignment.Center) { Text("ABS", color = c, fontSize = (size.value * 0.30f).sp, fontWeight = FontWeight.Black) }
        FaultSystem.AIRBAG -> Box(modifier.then(ring), contentAlignment = Alignment.Center) { Text("SRS", color = c, fontSize = (size.value * 0.30f).sp, fontWeight = FontWeight.Black) }
        FaultSystem.TRANSMISSION -> Box(modifier.then(ring), contentAlignment = Alignment.Center) { Text("AT", color = c, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Black) }
    }
}

/** Distinct fault groups present in the list, in display order. */
fun faultSystems(dtcs: List<Dtc>): List<FaultSystem> = dtcs.map { it.system }.distinct().sortedBy { it.ordinal }

/** The row of warning lights shown on the home page and in the cluster. Empty when the car has no faults. */
@Composable
fun TelltaleRow(dtcs: List<Dtc>, size: Dp = 46.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        faultSystems(dtcs).forEach { Telltale(it, size) }
    }
}
