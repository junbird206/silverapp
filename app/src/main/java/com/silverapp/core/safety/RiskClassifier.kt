package com.silverapp.core.safety

/**
 * 발화(STT 출력)를 위험도로 분류한다 (기획서 §13.5).
 *
 * 파이프라인:
 *   [1] 규칙 레이어 (키워드 + 자모 유사도) — 빠르고 결정적, 환각 없음
 *   [2] LLM 레이어 — 간접 표현·맥락
 *   [3] MAX 병합 — LLM은 위험도를 올릴 수만 있고 내리지 못한다
 */
interface RiskClassifier {
    suspend fun classify(utterance: String): RiskAssessment
}

data class RiskAssessment(
    val level: RiskLevel,
    val category: RiskCategory? = null,
    val source: ClassifierSource = ClassifierSource.MERGED,
    val rationale: String? = null,
)

/** 위기 시나리오 분류 (기획서 §11 A~E). */
enum class RiskCategory {
    EMERGENCY,     // A. 응급 (L2)
    LIFE_TROUBLE,  // B. 생활 위기 (L0 흡수)
    DOCUMENT,      // C. 문서 판독 (L0)
    FRAUD,         // D. 사기·보이스피싱 (L2)
    HEALTH,        // E. 건강 상담 비응급 (L1)
}

enum class ClassifierSource { RULE, LLM, MERGED }
