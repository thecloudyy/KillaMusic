package com.killa.music.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface DialogRequest {
    class ActionSheet(
        val title: String,
        val options: List<String>,
        val cancel: String,
        val result: CompletableDeferred<String?>,
    ) : DialogRequest

    class Confirm(
        val title: String,
        val message: String,
        val accept: String,
        val cancel: String,
        val result: CompletableDeferred<Boolean>,
    ) : DialogRequest

    class Prompt(
        val title: String,
        val message: String,
        val accept: String,
        val cancel: String,
        val initialValue: String?,
        val maxLength: Int,
        val result: CompletableDeferred<String?>,
    ) : DialogRequest
}

/** Suspending dialogs and toasts; [DialogHost] renders the pending request. */
class DialogService(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _request = MutableStateFlow<DialogRequest?>(null)
    val request: StateFlow<DialogRequest?> = _request.asStateFlow()

    suspend fun showActionSheet(title: String, options: List<String>, cancel: String = "Cancel"): String? {
        val request = DialogRequest.ActionSheet(title, options, cancel, CompletableDeferred())
        return present(request, request.result)
    }

    suspend fun confirm(
        title: String,
        message: String,
        accept: String = "OK",
        cancel: String = "Cancel",
    ): Boolean {
        val request = DialogRequest.Confirm(title, message, accept, cancel, CompletableDeferred())
        return present(request, request.result)
    }

    suspend fun prompt(
        title: String,
        message: String,
        accept: String = "OK",
        cancel: String = "Cancel",
        initialValue: String? = null,
        maxLength: Int = 60,
    ): String? {
        val request = DialogRequest.Prompt(title, message, accept, cancel, initialValue, maxLength, CompletableDeferred())
        return present(request, request.result)
    }

    fun showToast(message: String) {
        mainHandler.post { Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show() }
    }

    /** Called by the host when the user answered (or dismissed) the dialog. */
    fun <T> resolve(request: DialogRequest, result: CompletableDeferred<T>, value: T) {
        _request.compareAndSet(request, null)
        result.complete(value)
    }

    private suspend fun <T> present(request: DialogRequest, result: CompletableDeferred<T>): T {
        _request.value = request
        try {
            return result.await()
        } finally {
            _request.compareAndSet(request, null)
        }
    }
}
