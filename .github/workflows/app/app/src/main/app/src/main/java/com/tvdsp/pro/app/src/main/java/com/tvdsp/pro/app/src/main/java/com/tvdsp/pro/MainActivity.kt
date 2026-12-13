package com.tvdsp.pro

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(this)
        startDspService()

        setContent {
            var settings by remember { mutableStateOf(store.load()) }

            fun update(newSettings: DspSettings) {
                settings = newSettings
                store.save(newSettings)
                startDspService()
            }

            TvDspScreen(settings = settings, onUpdate = ::update)
        }
    }

    private fun startDspService() {
        val intent = Intent(this, TvDspService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvDspScreen(settings: DspSettings, onUpdate: (DspSettings) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1117))
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("TV DSP Pro — Studio Audio", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Button(onClick = { onUpdate(settings.copy(enabled = !settings.enabled)) }) {
                    Text(if (settings.enabled) "DSP: ON" else "DSP: OFF")
                }
            }
        }

        item {
            Text("Company-Tuned Presets", color = Color(0xFF9BA3B4), fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(DspPresets.ALL_PRESETS.keys.toList()) { name ->
                    val isSelected = settings.presetName == name
                    Button(onClick = { DspPresets.ALL_PRESETS[name]?.let { onUpdate(it.copy(enabled = settings.enabled)) } }) {
                        Text(if (isSelected) "✓ $name" else name)
                    }
                }
            }
        }

        item {
            DpadControlRow("Bass Booster", "${String.format("%.1f", settings.bassBoostDb)} dB",
                onMinus = { onUpdate(settings.copy(presetName = "Custom", bassBoostDb = (settings.bassBoostDb - 1f).coerceIn(-6f, 12f))) },
                onPlus = { onUpdate(settings.copy(presetName = "Custom", bassBoostDb = (settings.bassBoostDb + 1f).coerceIn(-6f, 12f))) })
        }

        item {
            DpadControlRow("Treble Enhancer", "${String.format("%.1f", settings.trebleBoostDb)} dB",
                onMinus = { onUpdate(settings.copy(presetName = "Custom", trebleBoostDb = (settings.trebleBoostDb - 1f).coerceIn(-6f, 12f))) },
                onPlus = { onUpdate(settings.copy(presetName = "Custom", trebleBoostDb = (settings.trebleBoostDb + 1f).coerceIn(-6f, 12f))) })
        }

        item {
            DpadControlRow("Surround Virtualizer", "${settings.virtualizerStrength / 10}%",
                onMinus = { onUpdate(settings.copy(presetName = "Custom", virtualizerStrength = (settings.virtualizerStrength - 100).coerceIn(0, 1000))) },
                onPlus = { onUpdate(settings.copy(presetName = "Custom", virtualizerStrength = (settings.virtualizerStrength + 100).coerceIn(0, 1000))) })
        }

        item {
            DpadControlRow("Clear Dialogue Boost", "${String.format("%.1f", settings.dialogueBoostDb)} dB",
                onMinus = { onUpdate(settings.copy(presetName = "Custom", dialogueBoostDb = (settings.dialogueBoostDb - 0.5f).coerceIn(0f, 8f))) },
                onPlus = { onUpdate(settings.copy(presetName = "Custom", dialogueBoostDb = (settings.dialogueBoostDb + 0.5f).coerceIn(0f, 8f))) })
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Night Mode Compressor (DRC)", color = Color.White, fontSize = 18.sp)
                Button(onClick = { onUpdate(settings.copy(presetName = "Custom", nightModeCompressor = !settings.nightModeCompressor)) }) {
                    Text(if (settings.nightModeCompressor) "ENABLED" else "DISABLED")
                }
            }
        }

        item {
            Text("10-Band Equalizer (D-Pad +/-)", color = Color(0xFF9BA3B4), fontSize = 16.sp)
        }

        items(DspPresets.BAND_LABELS.indices.toList()) { idx ->
            val label = DspPresets.BAND_LABELS[idx]
            val valDb = settings.bandGains[idx]
            DpadControlRow("Band $label", "${String.format("%.1f", valDb)} dB",
                onMinus = {
                    val copy = settings.bandGains.copyOf()
                    copy[idx] = (copy[idx] - 1f).coerceIn(-12f, 12f)
                    onUpdate(settings.copy(presetName = "Custom", bandGains = copy))
                },
                onPlus = {
                    val copy = settings.bandGains.copyOf()
                    copy[idx] = (copy[idx] + 1f).coerceIn(-12f, 12f)
                    onUpdate(settings.copy(presetName = "Custom", bandGains = copy))
                })
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DpadControlRow(title: String, valueText: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF181D27))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onMinus) { Text("  -  ") }
            Text(valueText, color = Color(0xFF58A6FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Button(onClick = onPlus) { Text("  +  ") }
        }
    }
}
