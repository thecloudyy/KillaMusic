package com.killa.music.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Environment
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

object TimeFormatter {
    fun format(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours >= 1L) {
            "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.ROOT, minutes, seconds)
        }
    }
}

fun formatSize(bytes: Long): String {
    val units = arrayOf("B", "KB", "MB", "GB")
    var size = bytes.coerceAtLeast(0L).toDouble()
    var unit = 0
    while (size >= 1024 && unit < units.size - 1) {
        size /= 1024
        unit++
    }
    val text = if (size % 1.0 == 0.0 || unit == 0) "%.0f".format(Locale.ROOT, size) else "%.1f".format(Locale.ROOT, size)
    return "$text ${units[unit]}"
}

fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02X".format(Locale.ROOT, it) }

/** Writes [text] to a temp file first and then swaps it in, so a crash never leaves a half-written file. */
fun File.writeTextAtomically(text: String) {
    val temp = File(parentFile, "$name.tmp")
    temp.writeText(text, Charsets.UTF_8)
    if (!temp.renameTo(this)) {
        delete()
        if (!temp.renameTo(this)) {
            temp.delete()
            throw IOException("Could not replace $name")
        }
    }
}

class AppPaths(private val context: Context) {
    val libraryFile: File get() = File(context.filesDir, "library.json")

    val downloadsIndexFile: File get() = File(context.filesDir, "downloads.json")

    val imageCacheDirectory: File get() = ensure(File(context.cacheDir, "thumbnails"))

    val downloadsDirectory: File
        get() {
            val external = try {
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            } catch (e: SecurityException) {
                null
            }
            return ensure(external ?: File(context.filesDir, "downloads"))
        }

    private fun ensure(directory: File): File {
        if (!directory.exists()) directory.mkdirs()
        return directory
    }
}

class ConnectivityMonitor(context: Context) {
    private val manager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    /** Emits whenever the active network, or its capabilities, change. */
    val changes: SharedFlow<Unit> = _changes

    init {
        try {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _changes.tryEmit(Unit)
                }

                override fun onLost(network: Network) {
                    _changes.tryEmit(Unit)
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    _changes.tryEmit(Unit)
                }
            })
        } catch (e: SecurityException) {
            // Missing ACCESS_NETWORK_STATE: connectivity changes are simply not observed.
        }
    }

    private fun capabilities(): NetworkCapabilities? = try {
        manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
    } catch (e: SecurityException) {
        null
    }

    val isOnline: Boolean
        get() = capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    val isUnmetered: Boolean
        get() {
            val caps = capabilities() ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
}
