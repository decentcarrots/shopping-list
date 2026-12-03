package app.shopping

import android.os.Bundle
import app.shopping.data.HttpTodoistApi
import app.shopping.data.PythonBridge
import app.shopping.data.TodoistApi

/** Real variant: the live Keep bridge and the official Todoist API. */
object BackendFactory {
    const val IS_MOCK = false
    const val KEEP_MODULE = "keep_bridge"

    fun todoistApi(token: String): TodoistApi = HttpTodoistApi(token)

    @Suppress("UNUSED_PARAMETER")
    suspend fun applyTestControls(extras: Bundle?, keepBridge: PythonBridge) = Unit
}
