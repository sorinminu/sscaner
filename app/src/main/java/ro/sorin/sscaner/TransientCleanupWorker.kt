package ro.sorin.sscaner

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File

/** Șterge copia temporară trimisă fără păstrare, după o oră. */
class TransientCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        inputData.getString(KEY_PATH)?.let { File(it).delete() }
        return Result.success()
    }

    companion object {
        const val KEY_PATH = "path"
    }
}
