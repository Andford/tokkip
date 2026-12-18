package mx.loperstack.tokkipfit.ui

// Ajustes → Actualizaciones: a newer Tokkip Fit from its GitHub releases
// (mx.loperstack.tokkip.update.Updater, shared with Tokkip and Tokkip Notas).
// Opening Ajustes looks once by itself, if allowed; installing is the person's
// tap, and Android asks before replacing the app (its data stays).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import mx.loperstack.tokkip.update.Releases
import mx.loperstack.tokkip.update.Update
import mx.loperstack.tokkip.update.Updater

@Composable
fun UpdatesSection() {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(Updater.enabled(context)) }
    var found by remember { mutableStateOf<Update?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf("") }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }

    fun why(e: Throwable) = if (e.message == "broken") "La descarga llegó incompleta, así que no la instalé. Inténtalo otra vez." else "No pude llegar a GitHub. ¿Hay internet?"
    fun look(quiet: Boolean) = scope.launch {
        busy = true
        msg = ""
        runCatching { Updater.check(context, Releases.FIT) }
            .onSuccess { found = it; if (it == null && !quiet) msg = "Ya tienes la versión más nueva." }
            .onFailure { if (!quiet) msg = why(it) }
        busy = false
    }
    LaunchedEffect(Unit) { if (on) look(quiet = true) }

    Text("Actualizaciones", style = MaterialTheme.typography.titleMedium, color = cs.primary)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Avisarme de versiones nuevas", style = MaterialTheme.typography.bodyLarge)
            Text("Tienes la versión $version. Solo le pregunta a GitHub.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(on, { on = it; Updater.setEnabled(context, it) })
    }
    val u = found
    if (u == null) {
        FilledTonalButton(onClick = { if (!busy) look(quiet = false) }) {
            Icon(Icons.Rounded.Refresh, null)
            Text(if (busy) "  Buscando…" else "  Buscar actualizaciones")
        }
    } else {
        Text("La versión ${u.version} está lista", style = MaterialTheme.typography.titleSmall)
        for (n in u.notes.take(5)) Text("• $n", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        val p = progress
        if (p == null) {
            Button(onClick = {
                if (!Updater.canInstall(context)) {
                    msg = "Permite que Tokkip Fit instale su versión nueva (solo esta vez) y vuelve a tocar Actualizar."
                    Updater.askPermission(context)
                } else {
                    scope.launch {
                        msg = ""
                        progress = 0f
                        runCatching {
                            val apk = Updater.download(context, u) { progress = it }
                            progress = 1f
                            Updater.install(context, apk)
                        }.onSuccess {
                            msg = "Android te va a preguntar si actualizas. Fit se cierra y vuelve con todos tus entrenamientos."
                        }.onFailure {
                            progress = null
                            msg = why(it)
                        }
                    }
                }
            }) {
                Icon(Icons.Rounded.SystemUpdate, null)
                Text("  Actualizar a la ${u.version}")
            }
        } else {
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            Text(if (p >= 1f) "Listo, abriendo el instalador…" else "Descargando ${(p * 100).toInt()}%…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
    if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
}
