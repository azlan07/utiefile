package id.rak.app

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import id.rak.app.core.Permissions
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.StorageRepository

/** Everything that lives as long as the process. Built by hand: the app is small enough without a DI framework. */
class AppContainer(context: Context) {
    val permissions = Permissions(context)
    val storage = StorageRepository(context)
    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("settings") },
    )
}
