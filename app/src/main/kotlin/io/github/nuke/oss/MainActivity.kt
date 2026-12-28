package io.github.nuke.oss

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import io.github.nuke.oss.assembly.AndroidLogSink
import io.github.nuke.oss.assembly.BUILD_ID
import io.github.nuke.oss.assembly.HOST_SCOPE
import io.github.nuke.oss.assembly.StandaloneBackend
import io.github.nuke.oss.i18n.StringTable
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.runtime.log.Log
import io.github.nuke.oss.ui.SettingsLauncher
import io.github.nuke.oss.ui.SettingsPage
import java.io.File
import kotlin.concurrent.thread

/** The module's own app (docs/10 section 9): how to enable the module, its version, and a way into the host's settings. */
class MainActivity : Activity() {
    private var page: SettingsPage? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.sink = AndroidLogSink
        Strings.install(resources)
        val info = mapOf("version" to BuildConfig.VERSION_NAME, "buildId" to BUILD_ID, "buildType" to BuildConfig.BUILD_TYPE)
        val backend = StandaloneBackend(info, { StringTable.keys.associateWith { Strings.byName(it) } }, ::openHost, ::exportApk)
        page = SettingsPage(this, backend, assets, night = { null }, BuildConfig.DEBUG, "standalone", window, pictures = null, ::finish).also { setContentView(it.view) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Replaces onBackPressed, which the system no longer calls for apps that target API 36 or later.
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { page?.back() }
        }
    }

    override fun onDestroy() {
        page?.close()
        super.onDestroy()
    }

    /** Android 12 and older; later versions use the callback registered in [onCreate]. */
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        page?.back() ?: finish()
    }

    /** The APK is a Zygisk module as it is (docs/04 section 8). */
    private fun exportApk(): Boolean = try {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "nuke-${BuildConfig.VERSION_NAME}.zip")
        startActivityForResult(intent, EXPORT)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val target = data?.data
        if (requestCode != EXPORT || resultCode != RESULT_OK || target == null) return
        val app = applicationContext
        thread(name = "nuke-export") {
            val message = try {
                checkNotNull(app.contentResolver.openOutputStream(target, "wt")) { "No stream" }.use { out ->
                    File(app.applicationInfo.sourceDir).inputStream().use { it.copyTo(out) }
                }
                "web_export_done"
            } catch (e: Exception) {
                Log.e("export failed", e)
                "web_export_failed"
            }
            Handler(Looper.getMainLooper()).post { Toast.makeText(app, Strings.byName(message), Toast.LENGTH_LONG).show() }
        }
    }

    private fun openHost(): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(HOST_SCOPE.packageName) ?: return false
        startActivity(intent.putExtra(SettingsLauncher.EXTRA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    private companion object {
        const val EXPORT = 1
    }
}
