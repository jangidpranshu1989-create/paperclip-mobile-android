package ing.paperclip.mobile

import android.content.Context
import ing.paperclip.mobile.core.adapter.AdapterRegistry
import ing.paperclip.mobile.core.adapter.defaultOkHttpClient
import ing.paperclip.mobile.core.db.PaperclipDatabase
import ing.paperclip.mobile.core.engine.CompanyPortability
import ing.paperclip.mobile.core.engine.ControlPlaneEngine
import ing.paperclip.mobile.core.engine.HeartbeatEngine
import ing.paperclip.mobile.core.prefs.AppPreferences
import ing.paperclip.mobile.core.remote.RemotePaperclipClient
import ing.paperclip.mobile.core.security.AndroidKeystoreSecretsVault
import ing.paperclip.mobile.core.security.SecretsStore

class AppContainer(context: Context) {
    val httpClient = defaultOkHttpClient()
    val db: PaperclipDatabase = PaperclipDatabase.create(context)
    val secretsVault: SecretsStore = AndroidKeystoreSecretsVault(context)
    val prefs = AppPreferences(context)
    val engine = ControlPlaneEngine(db, secretsVault)
    val adapterRegistry = AdapterRegistry(httpClient)
    val heartbeatEngine = HeartbeatEngine(db, engine, adapterRegistry)
    val portability = CompanyPortability(db, engine)
    val remoteClient = RemotePaperclipClient(httpClient)
}
