package com.silverapp.core.llm

import kotlinx.coroutines.flow.Flow

/**
 * LLM 추상화 (기획서 §13.2).
 *
 * - 저지연 우선(Gemini Flash급).
 * - **모델명은 절대 하드코딩하지 않고 [LlmConfig] 로 주입한다.** 어떤 벤더든 이 인터페이스 뒤로 숨긴다.
 * - 원가: 월 $1 내외/사용자 — 문제 아님 (§13.3).
 */
interface LlmClient {
    suspend fun complete(request: LlmRequest): LlmResponse
    fun stream(request: LlmRequest): Flow<LlmChunk>
}

enum class Role { SYSTEM, USER, ASSISTANT }

data class LlmMessage(val role: Role, val content: String)

data class LlmConfig(
    /** DI/원격설정에서 주입. 코드에 상수로 박지 않는다 (§13.2). */
    val model: String,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 512,
)

data class LlmRequest(
    val messages: List<LlmMessage>,
    val config: LlmConfig,
)

data class LlmResponse(val text: String)

data class LlmChunk(val delta: String)
