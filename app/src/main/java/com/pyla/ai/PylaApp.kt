package com.pyla.ai

import android.app.Application
import android.content.Context
import com.pyla.ai.engine.PylaLog as Log
import com.pyla.ai.diagnostics.DiagnosticLog
import org.opencv.android.OpenCVLoader

class PylaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        DiagnosticLog.event("app.start", "process_start")
        Log.i("Pyla", "=== PylaAI starting ===")
        try {
            val ok = OpenCVLoader.initLocal()
            // OpenCV's thread pool is process-wide. Set it before any reader starts, not
            // when ORT changes model tiers while another thread is inside matchTemplate.
            if (ok) org.opencv.core.Core.setNumThreads(1)
            Log.i("Pyla", "OpenCV initLocal: $ok")
            if (!ok) DiagnosticLog.failure("app", "opencv_init", "init_returned_false")
        } catch (t: Throwable) {
            DiagnosticLog.failure("app", "opencv_init", "init_exception", t)
            Log.e(TAG, "OpenCV init failed", t)
        }
    }

    companion object {
        private const val TAG = "PylaApp"
        @Volatile private var instance: PylaApp? = null
        fun get(): PylaApp = instance!!
        fun ctx(): Context = instance!!.applicationContext
    }
}