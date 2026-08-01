package com.silverapp.core.voice

import com.silverapp.core.llm.LlmClient
import com.silverapp.core.llm.LlmConfig
import com.silverapp.core.llm.LlmMessage
import com.silverapp.core.llm.LlmRequest
import com.silverapp.core.llm.Role
import com.silverapp.core.memory.ConversationMemory
import com.silverapp.core.memory.ConversationTurn
import com.silverapp.domain.persona.Persona
import com.silverapp.domain.persona.PersonaPromptFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Phase 1 핵심 루프의 뼈대 구현.
 *
 * 흐름: 인사 → 관대한 청취 → 응답 지연 마스킹(필러) → LLM 응답 → 재생 → 기억 저장 → 다시 청취.
 * (스펙 v1.0 §3)
 *
 * 실제 엔진(STT/LLM/TTS)은 모두 인터페이스 뒤에 있으며 [com.silverapp.di.ServiceLocator] 에서 주입된다.
 */
class DefaultVoicePipeline(
    private val scope: CoroutineScope,
    private val persona: Persona,
    private val stt: SpeechRecognizer,
    private val tts: SpeechSynthesizer,
    private val llm: LlmClient,
    private val memory: ConversationMemory,
    private val llmConfig: LlmConfig,
) : VoicePipeline {

    private val _state = MutableStateFlow<PipelineState>(PipelineState.Idle)
    override val state: StateFlow<PipelineState> = _state.asStateFlow()

    override fun start() {
        scope.launch {
            // 1) 앱이 먼저 말을 건다 (§4.2)
            val greeting = PersonaPromptFactory.greeting(persona)
            _state.value = PipelineState.Greeting(greeting)
            tts.speak(greeting)

            // 2) 관대한 청취 (§4.2)
            _state.value = PipelineState.Listening
            stt.listen().collect { event ->
                if (event is SttEvent.Final) handleUtterance(event.text)
            }
        }
    }

    private suspend fun handleUtterance(text: String) {
        // 3) 응답 지연 마스킹 — 즉시 필러 재생.
        //    실측 근거: Flash 응답 중앙 900ms, 꼬리 최대 58초. 침묵을 그대로 두지 않는다.
        //    TODO: LLM 호출에 타임아웃 + 이탈 경로 (설계 기록 2026-07-31 §3)
        val filler = ResponseFillers.random()
        _state.value = PipelineState.Thinking(filler)
        tts.speak(filler)

        // 5) LLM 응답 (모델명은 주입된 config에서. 하드코딩 금지 §13.2)
        val response = llm.complete(
            LlmRequest(
                messages = listOf(
                    LlmMessage(Role.SYSTEM, PersonaPromptFactory.systemPrompt(persona)),
                    LlmMessage(Role.USER, text),
                ),
                config = llmConfig,
            ),
        )

        // 6) 재생 + 기억 저장 (§13.4)
        _state.value = PipelineState.Speaking(response.text)
        tts.speak(response.text)
        memory.appendTurn(ConversationTurn(Role.USER, text))
        memory.appendTurn(ConversationTurn(Role.ASSISTANT, response.text))

        // 7) 다시 청취
        _state.value = PipelineState.Listening
        // TODO(§8.1): 대화 종료 시 "내일 이맘때 또 얘기 나눌까요?" 다음 약속 예약.
    }

    override fun stop() {
        tts.stop()
        _state.value = PipelineState.Idle
    }
}
