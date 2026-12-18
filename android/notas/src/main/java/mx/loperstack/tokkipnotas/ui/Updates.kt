package mx.loperstack.tokkipnotas.ui

// Ajustes → Actualizaciones: a newer Tokkip Notas from its GitHub releases
// (mx.loperstack.tokkip.update.Updater, shared with Tokkip Notas and Fit).
// Opening Ajustes looks once by itself, if allowed; installing is the person's
// tap, and Android asks before replacing the app (its data stays).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import mx.loperstack.tokkip.update.Releases
import mx.loperstack.tokkip.update.Update
import mx.loperstack.tokkip.update.Updater

@Composable
fun UpdatesSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(Updater.enabled(context)) }
    var found by remember { mutableStateOf<Update?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf("") }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }

    fun why(e: Throwable) = when {
        e.message == "broken" -> "La descarga llegó incompleta, así que no la instalé. Inténtalo otra vez."
        else -> "No pude llegar a GitHub. ¿Hay internet?"
    }
    fun look(quiet: Boolean) = scope.launch {
        busy = true
        msg = ""
        runCatching { Updater.check(context, Releases.NOTAS) }
            .onSuccess { found = it; if (it == null && !quiet) msg = "Ya tienes la versión más nueva." }
            .onFailure { if (!quiet) msg = why(it) }
        busy = false
    }
    // Opening Ajustes looks once by itself (if allowed).
    LaunchedEffect(Unit) { if (on) look(quiet = true) }

    SectionLabel("ACTUALIZACIONES")
    Panel(Modifier.fillMaxWidth(), padding = 16.dp) {
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Avisarme de versiones nuevas", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Label("Tienes la versión $version. Solo le pregunta a GitHub.", Ink.Dim2, 12.sp, FontWeight.Normal)
        }
        androidx.compose.material3.Switch(on, { on = it; Updater.setEnabled(context, it) }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Ink.Violet))
    }
    Spacer(Modifier.height(10.dp))
    val u = found
    if (u == null) {
        ExpressiveButton(if (busy) "Buscando…" else "Buscar actualizaciones", icon = Icons.Rounded.Refresh, container = Ink.CardHigh, content = Ink.Text) {
            if (!busy) look(quiet = false)
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Text("La versión ${u.version} está lista", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            for (n in u.notes.take(5)) Label("• $n", Ink.Dim2)
            Spacer(Modifier.height(10.dp))
            val p = progress
            if (p == null) {
                ExpressiveButton("Actualizar a la ${u.version}", icon = Icons.Rounded.SystemUpdate) {
                    if (!Updater.canInstall(context)) {
                        msg = "Permite que Tokkip Notas instale su versión nueva (solo esta vez) y vuelve a tocar Actualizar."
                        Updater.askPermission(context)
                        return@ExpressiveButton
                    }
                    scope.launch {
                        msg = ""
                        progress = 0f
                        runCatching {
                            val apk = Updater.download(context, u) { progress = it }
                            progress = 1f
                            Updater.install(context, apk)
                        }.onSuccess {
                            msg = "Android te va a preguntar si actualizas. Tokkip Notas se cierra y vuelve con todas tus notas."
                        }.onFailure {
                            progress = null
                            msg = why(it)
                        }
                    }
                }
            } else {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)), color = Ink.Violet, trackColor = Ink.CardHigh)
                Spacer(Modifier.height(6.dp))
                Label(if (p >= 1f) "Listo, abriendo el instalador…" else "Descargando ${(p * 100).toInt()}%…", Ink.Dim2)
            }
        }
    }
    if (msg.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Label(msg, Ink.Dim2, 12.sp)
    }
    }
}
