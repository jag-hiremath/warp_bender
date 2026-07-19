package com.warpbender.attitudeindicator.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.warpbender.attitudeindicator.sensors.Attitude
import com.warpbender.attitudeindicator.ui.theme.InstrumentAircraft
import com.warpbender.attitudeindicator.ui.theme.InstrumentBezel
import com.warpbender.attitudeindicator.ui.theme.InstrumentGround
import com.warpbender.attitudeindicator.ui.theme.InstrumentMarking
import com.warpbender.attitudeindicator.ui.theme.InstrumentSky
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.cos

/**
 * Sign conventions for the raw fused [Attitude] (which follows Android's
 * SensorManager.getOrientation convention). Android's roll is positive for a
 * *left* bank, so it is negated here to match standard aviation convention
 * (positive roll = right wing down). If pitch or roll ever look inverted on a
 * particular device/mount, these two constants are the only thing to flip.
 */
private const val ROLL_SIGN = -1f
private const val PITCH_SIGN = 1f

@Composable
fun AttitudeScreen(attitude: Attitude?, onResetHorizon: () -> Unit = {}, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "ATTITUDE INDICATOR",
            color = InstrumentMarking,
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (attitude != null) {
                AttitudeGauge(
                    attitude = attitude,
                    modifier = Modifier
                        .fillMaxSize()
                        .aspectRatio(1f)
                )
            } else {
                Text(text = "Waiting for sensors…", color = InstrumentMarking)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HeadingTape(
            heading = attitude?.heading ?: 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (attitude != null) {
            val displayRoll = ROLL_SIGN * attitude.roll
            val displayPitch = PITCH_SIGN * attitude.pitch
            Text(
                text = "ROLL %+.1f°   PITCH %+.1f°   HDG %03.0f°"
                    .format(displayRoll, displayPitch, attitude.heading),
                color = InstrumentMarking,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onResetHorizon,
            enabled = attitude != null,
            colors = ButtonDefaults.buttonColors(containerColor = InstrumentBezel, contentColor = InstrumentMarking)
        ) {
            Text("RESET HORIZON")
        }
    }
}

@Composable
fun AttitudeGauge(attitude: Attitude, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    val displayRoll = ROLL_SIGN * attitude.roll
    val displayPitch = PITCH_SIGN * attitude.pitch
    // The ball (and the roll scale riding with it) rotates opposite to the
    // aircraft's bank, since it represents the world moving around a fixed
    // aircraft symbol.
    val ballRotationDeg = -displayRoll

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f
        val ballRadius = radius * 0.78f
        val pixelsPerDegree = ballRadius / 25f

        drawBall(center, ballRadius, ballRotationDeg, displayPitch, pixelsPerDegree, textMeasurer)
        drawBezel(center, radius, ballRadius)
        drawRollScale(center, radius, ballRotationDeg)
        drawFixedAircraftSymbol(center, radius)
    }
}

private fun DrawScope.drawBall(
    center: Offset,
    ballRadius: Float,
    ballRotationDeg: Float,
    pitchDeg: Float,
    pixelsPerDegree: Float,
    textMeasurer: TextMeasurer
) {
    val clip = Path().apply { addOval(Rect(center, ballRadius)) }
    clipPath(clip) {
        rotate(degrees = ballRotationDeg, pivot = center) {
            translate(top = pitchDeg * pixelsPerDegree) {
                val big = ballRadius * 3f

                drawRect(
                    color = InstrumentSky,
                    topLeft = Offset(center.x - big, center.y - big),
                    size = Size(big * 2, big)
                )
                drawRect(
                    color = InstrumentGround,
                    topLeft = Offset(center.x - big, center.y),
                    size = Size(big * 2, big)
                )
                drawLine(
                    color = InstrumentMarking,
                    start = Offset(center.x - big, center.y),
                    end = Offset(center.x + big, center.y),
                    strokeWidth = 4f
                )

                for (p in -80..80 step 10) {
                    if (p == 0) continue
                    val y = center.y - p * pixelsPerDegree
                    val isMajor = p % 20 == 0
                    val halfWidth = if (isMajor) ballRadius * 0.28f else ballRadius * 0.14f
                    drawLine(
                        color = InstrumentMarking,
                        start = Offset(center.x - halfWidth, y),
                        end = Offset(center.x + halfWidth, y),
                        strokeWidth = 3f
                    )
                    if (isMajor) {
                        val label = textMeasurer.measure(
                            abs(p).toString(),
                            style = TextStyle(color = InstrumentMarking, fontSize = 11.sp)
                        )
                        drawText(
                            textLayoutResult = label,
                            topLeft = Offset(center.x - halfWidth - label.size.width - 6f, y - label.size.height / 2f)
                        )
                        drawText(
                            textLayoutResult = label,
                            topLeft = Offset(center.x + halfWidth + 6f, y - label.size.height / 2f)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawBezel(center: Offset, radius: Float, ballRadius: Float) {
    val ringRadius = (radius + ballRadius) / 2f
    val ringWidth = radius - ballRadius
    drawCircle(color = InstrumentBezel, radius = ringRadius, center = center, style = Stroke(width = ringWidth))
    drawCircle(color = InstrumentMarking, radius = radius, center = center, style = Stroke(width = 3f))
}

private fun DrawScope.drawRollScale(center: Offset, radius: Float, ballRotationDeg: Float) {
    val tickOuter = radius * 0.98f
    val tickInner = radius * 0.86f
    val ticks = listOf(-60, -45, -30, -20, -10, 0, 10, 20, 30, 45, 60)

    for (a in ticks) {
        val angleRad = Math.toRadians((a + ballRotationDeg).toDouble())
        val ox = center.x + tickOuter * sin(angleRad).toFloat()
        val oy = center.y - tickOuter * cos(angleRad).toFloat()
        val ix = center.x + tickInner * sin(angleRad).toFloat()
        val iy = center.y - tickInner * cos(angleRad).toFloat()
        drawLine(
            color = InstrumentMarking,
            start = Offset(ix, iy),
            end = Offset(ox, oy),
            strokeWidth = if (a == 0) 5f else 3f
        )
    }

    // Fixed index pointing down at whichever tick the rotating scale has brought to 12 o'clock.
    val pointer = Path().apply {
        moveTo(center.x, center.y - radius * 0.90f)
        lineTo(center.x - radius * 0.05f, center.y - radius * 0.98f)
        lineTo(center.x + radius * 0.05f, center.y - radius * 0.98f)
        close()
    }
    drawPath(pointer, color = InstrumentMarking)
}

private fun DrawScope.drawFixedAircraftSymbol(center: Offset, radius: Float) {
    val wingLength = radius * 0.5f
    val gap = radius * 0.12f
    drawLine(
        color = InstrumentAircraft,
        start = Offset(center.x - wingLength - gap, center.y),
        end = Offset(center.x - gap, center.y),
        strokeWidth = 8f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = InstrumentAircraft,
        start = Offset(center.x + gap, center.y),
        end = Offset(center.x + wingLength + gap, center.y),
        strokeWidth = 8f,
        cap = StrokeCap.Round
    )
    drawCircle(color = InstrumentAircraft, radius = radius * 0.03f, center = center)
}

@Composable
fun HeadingTape(heading: Float, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier.background(InstrumentBezel)) {
        val centerX = size.width / 2f
        val pixelsPerDegree = size.width / 60f

        drawLine(
            color = InstrumentAircraft,
            start = Offset(centerX, 0f),
            end = Offset(centerX, size.height),
            strokeWidth = 4f
        )

        var h = (Math.floor((heading - 35).toDouble() / 5.0) * 5).toInt()
        val upperBound = heading + 35
        while (h <= upperBound) {
            val normalized = ((h % 360) + 360) % 360
            val x = centerX + (h - heading) * pixelsPerDegree
            if (x in -20f..(size.width + 20f)) {
                val isMajor = normalized % 30 == 0
                val tickHeight = if (isMajor) size.height * 0.5f else size.height * 0.25f
                drawLine(
                    color = InstrumentMarking,
                    start = Offset(x, size.height),
                    end = Offset(x, size.height - tickHeight),
                    strokeWidth = if (isMajor) 3f else 1.5f
                )
                if (isMajor) {
                    val label = textMeasurer.measure(
                        headingLabel(normalized),
                        style = TextStyle(color = InstrumentMarking, fontSize = 12.sp)
                    )
                    drawText(textLayoutResult = label, topLeft = Offset(x - label.size.width / 2f, 4f))
                }
            }
            h += 5
        }
    }
}

private fun headingLabel(normalizedDeg: Int): String = when (normalizedDeg) {
    0 -> "N"
    90 -> "E"
    180 -> "S"
    270 -> "W"
    else -> "%02d".format(normalizedDeg / 10)
}
