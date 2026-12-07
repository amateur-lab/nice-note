package lab.amateur.note.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import lab.amateur.note.domain.repository.SeedStateRepository

private val Context.seedStateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "seed_state",
)

/**
 * 使用 DataStore Preferences 记录默认分类/细项是否已补种。
 * 键名固定为 has_seeded_default_data。
 */
class SeedStateStore @Inject constructor(
    @ApplicationContext context: Context,
) : SeedStateRepository {

    private val dataStore = context.seedStateDataStore

    override suspend fun hasSeededDefaultData(): Boolean =
        dataStore.data.first()[HAS_SEEDED_DEFAULT_DATA] ?: false

    override suspend fun markDefaultDataSeeded() {
        dataStore.edit { preferences ->
            preferences[HAS_SEEDED_DEFAULT_DATA] = true
        }
    }

    private companion object {
        val HAS_SEEDED_DEFAULT_DATA = booleanPreferencesKey("has_seeded_default_data")
    }
}
