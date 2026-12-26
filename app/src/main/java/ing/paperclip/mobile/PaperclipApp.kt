package ing.paperclip.mobile

import android.app.Application
import ing.paperclip.mobile.core.worker.BackgroundScheduler

class PaperclipApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        BackgroundScheduler.ensureScheduled(this)
    }
}
