package com.silverapp.core.voice

/**
 * TTS 추상화 (기획서 §13.2). 클로바 보이스 / 내장.
 * **속도 약간 느리게, 따뜻한 톤.**
 */
interface SpeechSynthesizer {
    suspend fun speak(text: String, options: TtsOptions = TtsOptions())
    fun stop()
}

data class TtsOptions(
    /** 약간 느리게 (1.0 = 기본). */
    val speechRate: Float = 0.9f,
    val warmTone: Boolean = true,
)
