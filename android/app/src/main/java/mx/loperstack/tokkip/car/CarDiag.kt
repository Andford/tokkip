// When something fails in the car, Tokkip says what instead of Android Auto's
// "unexpected error": the car shows a short message with a Reintentar button,
// and the phone gets a notification with the details (what failed and where),
// so it can be fixed. Nothing leaves the phone.

package mx.loperstack.tokkip.car

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat

object CarDiag {
    private const val CHANNEL = "tk_car_diag"
    @Volatile private var installed = false
    @Volatile var last: String? = null
        private set

    /** Also catches what escapes everything else while Tokkip is in the car. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { report(app, "sin atrapar", e) }
            previous?.uncaughtException(t, e)
        }
    }

    /** What failed, in a few lines: the error and the first places in Tokkip's code it went through. */
    fun summary(e: Throwable): String {
        val root = generateSequence(e) { it.cause }.last()
        val frames = (e.stackTrace.toList() + (if (root !== e) root.stackTrace.toList() else emptyList()))
            .filter { it.className.startsWith("mx.loperstack") || it.className.startsWith("androidx.car") }
            .distinct().take(6)
            .joinToString("\n") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        val head = "${e.javaClass.simpleName}: ${e.message ?: ""}".trim()
        val cause = if (root !== e) "\nCausa: ${root.javaClass.simpleName}: ${root.message ?: ""}" else ""
        return head + cause + if (frames.isNotEmpty()) "\n$frames" else ""
    }

    fun report(context: Context, where: String, e: Throwable): String {
        val text = summary(e)
        last = text
        runCatching {
            context.getSharedPreferences("tokkip_car", Context.MODE_PRIVATE).edit()
                .putString("lastError", "${System.currentTimeMillis()} · $where\n$text").apply()
        }
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Tokkip en el carro", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Cuando algo falla en Android Auto, qué fue"
            })
            nm.notify(
                9200,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(mx.loperstack.tokkip.data.Store.statIcon(context))
                    .setContentTitle("Tokkip falló en el carro ($where)")
                    .setContentText(text.lineSequence().first())
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .build(),
            )
        }
        return text
    }

    fun clear() { last = null }
}
