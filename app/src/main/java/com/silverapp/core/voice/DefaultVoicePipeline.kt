package com.silverapp.core.voice

import com.silverapp.core.llm.LlmClient
import com.silverapp.core.llm.LlmConfig
import com.silverapp.core.llm.LlmMessage
import com.silverapp.core.llm.LlmRequest
import com.silverapp.core.llm.Role
import com.silverapp.core.memory.ConversationMemory
import com.silverapp.core.memory.ConversationTurn
import com.silverapp.core.safety.RiskClassifier
import com.silverapp.core.safety.RiskLevel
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
 * 흐름: 인사(§4.2) → 관대한 청취 → 안전 판단(§13.5) → 응답 지연 마스킹(§7.2)
 *       → LLM 응답 → 재생 → 기억 저장(§13.4) → 다시 청취.
 *
 * 실제 엔진(STT/LLM/TTS)은 모두 인터페이스 뒤에 있으며 [com.silverapp.di.ServiceLocator] 에서 주입된다.
 */
class DefaultVoicePipeline(
    private val scope: CoroutineScope,
    private val persona: Persona,
    private val stt: SpeechRecognizer,
    private val tts: SpeechSynthesizer,
    private val llm: LlmClient,
    private val classifier: RiskClassifier,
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
        // 3) 안전 판단 먼저 (§13.5). LLM 레이어는 위험도를 올릴 수만 있다.
        val risk = classifier.classify(text)
        if (risk.level == RiskLevel.L2_AMPLIFY) {
            _state.value = PipelineState.Amplified(risk)
            // TODO(Phase 2): L2 즉시 대응 플로우 + ④ 위급 카드 푸시 (§6.6 / §11-A, D)
            return
        }

        // 4) 응답 지연 마스킹 (§7.2) — 즉시 필러 재생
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
