package com.chfplayer.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.local.PlayerSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    store: LocalStore,
    onOpenAbout: () -> Unit,
) {
    val settings by store.settings.collectAsState(initial = PlayerSettings())
    val scope = rememberCoroutineScope()
    var pendingClear by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Text(
            "Pengaturan",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        )

        SectionTitle("Pemutaran")

        Text(
            "Bahasa subtitle yang otomatis dipilih saat video mulai. Jika server " +
                "pertama tidak menyediakannya, aplikasi mencari di provider lain.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        val languages =
            listOf(
                "id" to "Bahasa Indonesia",
                "en" to "English",
                "" to "Otomatis (ikuti server)",
            )
        languages.forEach { (value, label) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        scope.launch { store.saveSettings(settings.copy(preferredSubtitleLanguage = value)) }
                    }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(
                    selected = settings.preferredSubtitleLanguage == value,
                    onClick = {
                        scope.launch { store.saveSettings(settings.copy(preferredSubtitleLanguage = value)) }
                    },
                )
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Cari subtitle di server lain", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Coba provider lain sampai subtitle pilihan ditemukan. Video mungkin " +
                        "mulai sedikit lebih lama.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.tryAlternatesForSubtitle,
                onCheckedChange = { enabled ->
                    scope.launch { store.saveSettings(settings.copy(tryAlternatesForSubtitle = enabled)) }
                },
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        SectionTitle("Data")

        DangerRow(
            title = "Hapus riwayat tontonan",
            subtitle = "Semua progres resume akan hilang.",
            onClick = { pendingClear = "history" },
        )
        DangerRow(
            title = "Hapus favorit",
            subtitle = "Semua judul favorit akan hilang.",
            onClick = { pendingClear = "favorites" },
        )

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        SectionTitle("Tentang")

        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onOpenAbout() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Tentang CHF Player", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    pendingClear?.let { target ->
        val isHistory = target == "history"
        AlertDialog(
            onDismissRequest = { pendingClear = null },
            title = { Text(if (isHistory) "Hapus riwayat tontonan?" else "Hapus favorit?") },
            text = {
                Text(
                    if (isHistory) {
                        "Semua progres resume tontonan akan dihapus permanen dari perangkat ini."
                    } else {
                        "Semua judul favorit akan dihapus permanen dari perangkat ini."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (isHistory) store.clearHistory() else store.clearFavorites()
                        }
                        pendingClear = null
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClear = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun DangerRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName =
        remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                .getOrNull() ?: "1.0.0"
        }
    var showLicense by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
            Text("Tentang", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(52.dp),
                )
            }
            Text("CHF Player", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Streaming untuk katalog frameXTV.\nAndroid 10–17 (API 29–37)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                "Versi $versionName",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        AboutRow("Sumber data", "frameXTV API\ndengan metadata poster TMDB")
        AboutRow(
            "Atribusi TMDB",
            "This product uses the TMDB API but is not endorsed or certified by TMDB.",
        )
        AboutRow("API pihak ketiga", "frameXTV — tidak berafiliasi")
        AboutRow(
            "API mirror",
            "api.framextv.tech\n(failover: .fun / .xyz / .pro / .cc)",
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { showLicense = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Lisensi", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GNU GPL v3", style = MaterialTheme.typography.bodyLarge)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AboutRow("Pemutar", "Media3 ExoPlayer (HLS)")

        Text(
            "Proyek open-source komunitas untuk tujuan pembelajaran. Aplikasi ini " +
                "tidak meng-hosting konten apa pun; video diputar dari API pihak ketiga. " +
                "Tidak berafiliasi dengan frameXTV maupun TMDB — hormati hak cipta pemilik konten.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
        )
    }

    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Lisensi GPL v3") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Program ini adalah perangkat lunak bebas: kamu dapat " +
                            "mendistribusikan ulang dan/atau memodifikasinya di bawah " +
                            "ketentuan GNU General Public License versi 3 yang diterbitkan " +
                            "oleh Free Software Foundation.\n\n" +
                            "Program ini didistribusikan dengan harapan dapat bermanfaat, " +
                            "tetapi TANPA JAMINAN APA PUN, termasuk jaminan tersirat " +
                            "mengenai kelayakan untuk diperjualbelikan atau kesesuaiannya " +
                            "untuk tujuan tertentu. Lihat teks lengkap GPLv3 untuk detailnya.\n\n" +
                            "Teks lengkap tersedia di file LICENSE dalam repositori sumber.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicense = false }) { Text("Tutup") }
            },
        )
    }
}

@Composable
private fun AboutRow(
    label: String,
    value: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.End,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 24.dp),
        )
    }
}
