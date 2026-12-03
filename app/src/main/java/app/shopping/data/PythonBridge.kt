package app.shopping.data

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Serialised access to a Python module on Dispatchers.IO. Results are JSON strings. */
class PythonBridge(context: Context, private val moduleName: String) {
    private val app = context.applicationContext
    private val mutex = Mutex()
    private var module: PyObject? = null

    private fun module(): PyObject {
        module?.let { return it }
        if (!Python.isStarted()) Python.start(AndroidPlatform(app))
        return Python.getInstance().getModule(moduleName).also { module = it }
    }

    suspend fun call(fn: String, vararg args: Any?): JSONObject = withContext(Dispatchers.IO) {
        mutex.withLock {
            val raw = try {
                module().callAttr(fn, *args).toString()
            } catch (e: Exception) {
                // PyException messages can contain arguments; never surface them.
                throw BackendException(ErrorCode.ERROR, "Python error in $fn")
            }
            val o = JSONObject(raw)
            if (!o.optBoolean("ok")) {
                val code = when (o.optString("code")) {
                    "auth" -> ErrorCode.AUTH
                    "network" -> ErrorCode.NETWORK
                    "missing" -> ErrorCode.MISSING
                    else -> ErrorCode.ERROR
                }
                throw BackendException(code, o.optString("message", "Keep error"))
            }
            o
        }
    }
}
