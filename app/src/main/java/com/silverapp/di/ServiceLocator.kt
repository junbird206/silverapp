package com.silverapp.di

import android.content.Context
import com.silverapp.core.llm.LlmClient
import com.silverapp.core.llm.LlmConfig
import com.silverapp.core.memory.ConversationMemory
import com.silverapp.core.safety.MergingRiskClassifier
import com.silverapp.core.safety.RiskClassifier
import com.silverapp.core.safety.RuleBasedRiskClassifier
import com.silverapp.core.voice.DefaultVoicePipeline
import com.silverapp.core.voice.SpeechRecognizer
import com.silverapp.core.voice.SpeechSynthesizer
import com.silverapp.core.voice.VoicePipeline
import com.silverapp.data.FakeLlmClient
import com.silverapp.data.FakeSpeechRecognizer
import com.silverapp.data.FakeSpeechSynthesizer
import com.silverapp.data.InMemoryConversationMemory
import com.silverapp.data.StubLlmRiskClassifier
import com.silverapp.domain.persona.AddressCode
import com.silverapp.domain.persona.Persona
import kotlinx.coroutines.CoroutineScope

/**
 * 뼈대용 수동 DI. 실제 엔진(STT/LLM/TTS)을 한 곳에 모아 주입한다.
 * Phase 1 이후 Hilt 등으로 교체 가능하나, 지금은 의존성을 명시적으로 드러내는 편이 낫다.
 */
object ServiceLocator {

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    // TODO(§13.2): 모델명은 BuildConfig/원격설정에서 주입한다. 코드에 상수로 박지 않는다.
    private val llmConfig = LlmConfig(model = "REPLACE_WITH_INJECTED_MODEL")

    val llmClient: LlmClient by lazy { FakeLlmClient() }
    val speechRecognizer: SpeechRecognizer by lazy { FakeSpeechRecognizer() }
    val speechSynthesizer: SpeechSynthesizer by lazy { FakeSpeechSynthesizer() }
    val conversationMemory: ConversationMemory by lazy { InMemoryConversationMemory() }

    val riskClassifier: RiskClassifier by lazy {
        MergingRiskClassifier(
            ruleLayer = RuleBasedRiskClassifier(),
            llmLayer = StubLlmRiskClassifier(llmClient),
        )
    }

    // TODO(§12.3): 온보딩에서 자녀가 선택. 지금은 기본값(아들).
    val persona: Persona get() = Persona(AddressCode.ABEOM)

    fun newVoicePipeline(scope: CoroutineScope): VoicePipeline =
        DefaultVoicePipeline(
            scope = scope,
            persona = persona,
            stt = speechRecognizer,
            tts = speechSynthesizer,
            llm = llmClient,
            classifier = riskClassifier,
            memory = conversationMemory,
            llmConfig = llmConfig,
        )
}
