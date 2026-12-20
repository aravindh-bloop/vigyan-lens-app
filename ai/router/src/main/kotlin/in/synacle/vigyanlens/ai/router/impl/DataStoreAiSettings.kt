package `in`.synacle.vigyanlens.ai.router.impl

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.router.api.AiSettings
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val Context.aiSettingsStore by preferencesDataStore(name = "ai_settings")

/** "Use cloud for better answers", stored in DataStore; default **on** (D-082): online first, the on-device model when offline or when the student turns it off. */
@Singleton
internal class DataStoreAiSettings @Inject constructor(@ApplicationContext private val context: Context, dispatchers: AppDispatchers) : AiSettings {
  private val _useCloud = MutableStateFlow(true)
  override val useCloudForBetterAnswers: StateFlow<Boolean> = _useCloud

  init {
    CoroutineScope(SupervisorJob() + dispatchers.io).launch {
      context.aiSettingsStore.data.collect { _useCloud.value = it[KEY] ?: true }
    }
  }

  override suspend fun setUseCloudForBetterAnswers(enabled: Boolean) {
    _useCloud.value = enabled
    context.aiSettingsStore.edit { it[KEY] = enabled }
  }

  companion object {
    private val KEY = booleanPreferencesKey("use_cloud_for_better_answers")
  }
}
