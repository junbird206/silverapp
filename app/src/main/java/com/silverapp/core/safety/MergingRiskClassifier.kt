package com.silverapp.core.safety

/**
 * [3] MAX 병합 (기획서 §13.5): 규칙 레이어와 LLM 레이어를 합치되,
 * **LLM은 위험도를 올릴 수만 있고 내리지 못한다.**
 *
 * 이 클래스가 그 안전 불변식의 유일한 집행 지점이다.
 */
class MergingRiskClassifier(
    private val ruleLayer: RiskClassifier,
    private val llmLayer: RiskClassifier,
) : RiskClassifier {

    override suspend fun classify(utterance: String): RiskAssessment {
        val rule = ruleLayer.classify(utterance)
        val llm = llmLayer.classify(utterance)

        val merged = rule.level.raisedTo(llm.level)
        // 병합된 위험도를 결정한 쪽의 카테고리를 우선 채택.
        val category = if (merged == llm.level) (llm.category ?: rule.category) else rule.category

        return RiskAssessment(
            level = merged,
            category = category,
            source = ClassifierSource.MERGED,
            rationale = "rule=${rule.level}, llm=${llm.level} -> $merged",
        )
    }
}
