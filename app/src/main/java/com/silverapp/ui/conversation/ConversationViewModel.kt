package com.silverapp.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.silverapp.core.voice.PipelineState
import com.silverapp.di.ServiceLocator
import kotlinx.coroutines.flow.StateFlow

/**
 * 부모 쪽 대화 화면의 상태 보유자.
 * 화면 진입 즉시 파이프라인을 시작한다 — 앱이 먼저 말을 건다 (§4.2).
 */
class ConversationViewModel : ViewModel() {

    private val pipeline = ServiceLocator.newVoicePipeline(viewModelScope)
    val state: StateFlow<PipelineState> = pipeline.state

    init {
        pipeline.start()
    }

    override fun onCleared() {
        pipeline.stop()
    }
}
