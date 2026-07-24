package com.silverapp.data

import android.util.Log
import com.silverapp.core.llm.LlmChunk
import com.silverapp.core.llm.LlmClient
import com.silverapp.core.llm.LlmRequest
import com.silverapp.core.llm.LlmResponse
import com.silverapp.core.memory.ConversationMemory
import com.silverapp.core.memory.ConversationTurn
import com.silverapp.core.memory.LongTermMemory
import com.silverapp.core.safety.ClassifierSource
import com.silverapp.core.safety.RiskAssessment
import com.silverapp.core.safety.RiskClassifier
import com.silverapp.core.safety.RiskLevel
import com.silverapp.core.voice.SpeechRecognizer
import com.silverapp.core.voice.SpeechSynthesizer
import com.silverapp.core.voice.SttConfig
import com.silverapp.core.voice.SttEvent
import com.silverapp.core.voice.TtsOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * 뼈대 단계의 임시 구현들(Fake). Phase 1에서 실제 엔진으로 교체한다.
 *  - STT: 안드로이드 내장 (§13.2)
 *  - LLM: 저지연 모델 (§13.2, 인터페이스 뒤 추상화)
 *  - TTS: 클로바/내장 (§13.2)
 */

class FakeLlmClient : LlmClient {
    override suspend fun complete(request: LlmRequest): LlmResponse {
        delay(400) // 지연 흉내 — 응답 지연 마스킹(§7.2) 동작 확인용
        val lastUser = request.messages.lastOrNull()?.content.orEmpty()
        return LlmResponse("네, '$lastUser' 말씀이시군요. 제가 도와드릴게요. (뼈대 응답)")
    }

    override fun stream(request: LlmRequest): Flow<LlmChunk> = flow {
        emit(LlmChunk(complete(request).text))
    }
}

class FakeSpeechRecognizer : SpeechRecognizer {
    override fun listen(config: SttConfig): Flow<SttEvent> = flow {
        delay(1500)
        // 부록 A-1의 L0 예시("티비가 안 나와")로 전체 루프를 시연한다.
        emit(SttEvent.Final("티비가 안 나와"))
    }
}

class FakeSpeechSynthesizer : SpeechSynthesizer {
    override suspend fun speak(text: String, options: TtsOptions) {
        Log.d("SilverTTS", "🔊 $text")
        delay(300)
    }

    override fun stop() { /* no-op */ }
}

class InMemoryConversationMemory : ConversationMemory {
    private val turns = mutableListOf<ConversationTurn>()
    override suspend fun loadLongTerm(): LongTermMemory = LongTermMemory()
    override suspend fun appendTurn(turn: ConversationTurn) { turns += turn }
    override suspend fun summarizeAndPersist() { /* TODO(§13.4) */ }
}

/**
 * [2] LLM 위험 레이어 자리표시자 — 현재는 위험도를 올리지 않는다(항상 L0).
 * TODO(§13.5): LLM에게 간접 표현·맥락을 판단시켜 위험도를 '올리기만' 하게 한다.
 */
class StubLlmRiskClassifier(private val llm: LlmClient) : RiskClassifier {
    override suspend fun classify(utterance: String): RiskAssessment =
        RiskAssessment(RiskLevel.L0_ABSORB, source = ClassifierSource.LLM)
}
