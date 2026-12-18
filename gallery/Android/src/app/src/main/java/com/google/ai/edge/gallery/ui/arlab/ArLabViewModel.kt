package com.google.ai.edge.gallery.ui.arlab

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import `in`.synacle.vigyanlens.platform.ar.api.ArCapability
import `in`.synacle.vigyanlens.platform.ar.api.ArCapabilityManager
import `in`.synacle.vigyanlens.platform.ar.api.ArPlatform
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ArLabUiState(
  val checking: Boolean = false,
  val capability: ArCapability? = null,
)

internal sealed interface ArLabEvent {
  data object Retry : ArLabEvent
}

@Module
@InstallIn(SingletonComponent::class)
internal object ArLabModule {
  @Provides
  fun capabilityManager(@ApplicationContext context: Context): ArCapabilityManager =
    ArPlatform.capabilityManager(context)
}

@HiltViewModel
internal class ArLabViewModel @Inject constructor(
  private val manager: ArCapabilityManager,
) : ViewModel() {
  private val state = MutableStateFlow(ArLabUiState())
  val uiState = state.asStateFlow()

  init { onEvent(ArLabEvent.Retry) }

  fun onEvent(event: ArLabEvent) {
    when (event) {
      ArLabEvent.Retry -> {
        if (state.value.checking) return
        state.value = ArLabUiState(checking = true)
        viewModelScope.launch {
          state.value = ArLabUiState(capability = manager.check())
        }
      }
    }
  }
}
