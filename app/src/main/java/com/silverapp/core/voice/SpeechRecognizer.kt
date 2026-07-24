package com.silverapp.core.voice

import kotlinx.coroutines.flow.Flow

/**
 * STT 추상화 (기획서 §13.2). 안드로이드 내장(무료) 우선 검증 → 부족 시 클로바.
 *
 * **음성 입력은 관대하게** (§4.2): 침묵 임계값 2.5~3초+.
 * 실패해도 사용자 탓 안 함 — 되물음은 상위 레이어에서 "혹시 ○○ 말씀이세요?" 로 처리.
 */
interface SpeechRecognizer {
    fun listen(config: SttConfig = SttConfig()): Flow<SttEvent>
}

data class SttConfig(
    /** 관대한 침묵 임계값 (§4.2). */
    val silenceTimeoutMillis: Long = 3000,
    val languageTag: String = "ko-KR",
)

sealed interface SttEvent {
    data class Partial(val text: String) : SttEvent
    data class Final(val text: String) : SttEvent
    data object EndOfSpeech : SttEvent
    data class Error(val message: String) : SttEvent
}
