package com.silverapp.core.voice

import com.silverapp.core.safety.RiskAssessment
import kotlinx.coroutines.flow.StateFlow

/**
 * STT → (안전 판단) → LLM → TTS 오케스트레이션 (기획서 §13.2).
 *
 * 인터페이스 원칙 반영:
 *  - 앱이 먼저 말을 건다 (§4.2). 진입 시 UI가 아니라 음성 인사.
 *  - 조작 최소화 — 이상적 조작 수 = 0 (§4.2).
 */
interface VoicePipeline {
    val state: StateFlow<PipelineState>

    /** 위젯/화면 진입 즉시 호출 — 인사 후 관대한 청취를 시작한다. */
    fun start()
    fun stop()
}

sealed interface PipelineState {
    data object Idle : PipelineState

    /** 앱이 먼저 말을 건다 (§4.2). */
    data class Greeting(val text: String) : PipelineState

    data object Listening : PipelineState

    /** 응답 지연 마스킹 (§7.2) — LLM 대기 중 즉시 필러 재생. */
    data class Thinking(val filler: String) : PipelineState

    data class Speaking(val text: String) : PipelineState

    /** L2 증폭 (§6.6) — 자녀에게 즉시 알림. */
    data class Amplified(val assessment: RiskAssessment) : PipelineState
}

/**
 * 응답 지연 마스킹용 즉시 재생 필러 (기획서 §7.2).
 * 난이도 최저 / 체감 효과 최대 → MVP 필수. 부수 효과로 의인화 강화.
 */
object ResponseFillers {
    val phrases = listOf("아…", "음…", "잠시만요", "어디 보자")
    fun random(): String = phrases.random()
}
