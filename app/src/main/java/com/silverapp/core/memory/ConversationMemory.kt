package com.silverapp.core.memory

import com.silverapp.core.llm.Role

/**
 * 기억 구조 (기획서 §13.4).
 *
 * - 단기: 세션 컨텍스트
 * - 장기: 세션 종료 시 요약 → 저장 → 다음 세션에 주입
 *
 * 저장 대상: 건강 언급, 가족 근황, 반복 관심사, 감정 상태, 다음 약속(§8.1),
 *          그리고 **자녀에게 전달한 내역**(§6.7 투명성 — "너 우리 아들한테 뭐라 그랬냐?"에 답하기 위함).
 *
 * TODO(§13.4): 보관·암호화·파기 정책. 건강정보는 민감정보일 수 있어 별도 동의 요건 검토(§6.8-5).
 */
interface ConversationMemory {
    suspend fun loadLongTerm(): LongTermMemory
    suspend fun appendTurn(turn: ConversationTurn)

    /** 세션 종료 시 요약해서 장기 기억에 반영. */
    suspend fun summarizeAndPersist()
}

data class ConversationTurn(
    val role: Role,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class LongTermMemory(
    val healthNotes: List<String> = emptyList(),
    val familyNews: List<String> = emptyList(),
    val interests: List<String> = emptyList(),
    /** §8.1 다음 약속 (epoch millis). */
    val nextAppointment: Long? = null,
    /** §6.7 투명성: 자녀에게 실제로 전달한 내역. */
    val relayedToChild: List<String> = emptyList(),
)
