package com.silverapp.domain.persona

/**
 * 어르신과 AI의 관계 설정 (기획서 §7.1). 온보딩에서 자녀가 선택/입력한다 (§12.3).
 */
data class Persona(
    val addressCode: AddressCode,
    val elderName: String = "어르신",
    /** §4.3 야간 모드(22~06시). 상위에서 현재 시간에 따라 갱신. */
    val nightMode: Boolean = false,
)
