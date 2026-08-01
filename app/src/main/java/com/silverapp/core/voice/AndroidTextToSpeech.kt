package com.silverapp.core.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * 안드로이드 내장 [TextToSpeech] 구현 (스펙 v1.0 §4, 개발 순서 1단계).
 *
 * 설계상 까다로운 지점 두 개:
 *  1. 엔진 초기화가 **비동기**다. `speak()` 는 suspend 이므로 초기화 완료를 기다린 뒤 말한다.
 *  2. 재생 완료도 **콜백**으로 온다. 파이프라인이 인사 → 필러 → 응답을 순서대로 말해야 하므로
 *     발화가 끝날 때까지 suspend 한다.
 *
 * **실패해도 파이프라인을 멈추지 않는다.** 엔진이 없거나 한국어 데이터가 없으면
 * 로그를 남기고 조용히 건너뛴다 — 무한 대기로 대화 루프를 잠그는 쪽이 훨씬 나쁘다.
 *
 * 엔진은 [shutdown] 을 부르지 않는 한 앱 생명주기 동안 살아 있다. 의도된 것이다 —
 * 항상 대기하는 음성 비서라 매번 바인딩을 새로 맺으면 첫 발화가 눈에 띄게 늦어진다.
 */
class AndroidTextToSpeech(context: Context) : SpeechSynthesizer {

    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
    private val seq = AtomicLong(0)

    /** STT(2단계)가 붙으면 다른 스레드에서 speak() 가 들어올 수 있다. */
    @Volatile private var configured = false
    @Volatile private var unusable = false

    private val engine = TextToSpeech(context.applicationContext) { status ->
        val ok = status == TextToSpeech.SUCCESS
        if (!ok) Log.e(TAG, "엔진 초기화 실패 (status=$status). 기기에 TTS 엔진이 없거나 바인딩 실패.")
        ready.complete(ok)
    }

    override suspend fun speak(text: String, options: TtsOptions) {
        if (text.isBlank()) return
        if (!ensureReady(options)) {
            Log.w(TAG, "TTS 사용 불가 — 무음 처리: $text")
            return
        }

        Log.d(TAG, "🔊 $text")
        val id = "silver-${seq.incrementAndGet()}"
        val done = withTimeoutOrNull(timeoutFor(text, options.speechRate)) {
            suspendCancellableCoroutine { cont ->
                pending[id] = cont
                cont.invokeOnCancellation {
                    pending.remove(id)
                    engine.stop()
                }
                val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                if (result != TextToSpeech.SUCCESS) {
                    Log.e(TAG, "speak() 호출 실패 (result=$result)")
                    pending.remove(id)?.resume(Unit)
                }
            }
        }
        if (done == null) {
            pending.remove(id)
            Log.w(TAG, "재생 타임아웃 — 다음으로 넘어감: $text")
        }
    }

    override fun stop() {
        // engine.stop() 은 onDone 을 부르지 않는다. 직접 깨우지 않으면 타임아웃까지 매달린다.
        engine.stop()
        pending.keys.toList().forEach { pending.remove(it)?.resume(Unit) }
    }

    /** 앱 종료 시에만. 평소에는 부르지 않는다 — 클래스 주석 참고. */
    fun shutdown() {
        stop()
        engine.shutdown()
    }

    /**
     * 발화 길이에 비례한 타임아웃.
     *
     * 고정값을 쓰면 긴 응답이 **말하는 도중 잘린다** — 어르신에겐 말이 뚝 끊긴 것으로 들리고
     * 로그엔 경고만 남아 원인을 찾기 어렵다. 한국어 TTS 는 1.0 배속에서 대략 초당 7자.
     */
    private fun timeoutFor(text: String, rate: Float): Long {
        val charsPerSec = BASE_CHARS_PER_SEC * rate.coerceAtLeast(0.1f)
        val estimatedMs = (text.length / charsPerSec * 1000).toLong()
        return (estimatedMs * 2 + SPEAK_TIMEOUT_FLOOR_MS).coerceAtMost(SPEAK_TIMEOUT_CEILING_MS)
    }

    /** 초기화 대기 + 1회성 설정(리스너·언어). 실패하면 false. */
    private suspend fun ensureReady(options: TtsOptions): Boolean {
        if (unusable) return false // 한 번 실패한 원인은 재시도해도 그대로다. 로그 도배 방지.

        val ok = withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() } ?: run {
            Log.e(TAG, "엔진 초기화 타임아웃 (${INIT_TIMEOUT_MS}ms)")
            false
        }
        if (!ok) {
            unusable = true
            return false
        }

        if (!configured) {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    utteranceId?.let { pending.remove(it)?.resume(Unit) }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Log.e(TAG, "재생 오류 (utterance=$utteranceId, code=$errorCode)")
                    utteranceId?.let { pending.remove(it)?.resume(Unit) }
                }

                @Deprecated("API 21 이전 호환용. 신규 콜백은 errorCode 버전.")
                override fun onError(utteranceId: String?) {
                    Log.e(TAG, "재생 오류 (utterance=$utteranceId)")
                    utteranceId?.let { pending.remove(it)?.resume(Unit) }
                }
            })

            when (val r = engine.setLanguage(Locale.KOREAN)) {
                TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> {
                    Log.e(
                        TAG,
                        "한국어 음성 데이터 없음 (result=$r). " +
                            "기기 설정 > 일반 > 접근성 > 음성으로 읽어주기 에서 한국어를 내려받아야 한다.",
                    )
                    unusable = true
                    return false
                }
                else -> Log.i(TAG, "한국어 설정 완료 (result=$r)")
            }
            configured = true
        }

        // 어르신 대상 — 약간 느리게 (스펙 §4 "속도 약간 느리게, 따뜻한 톤")
        engine.setSpeechRate(options.speechRate)
        return true
    }

    private companion object {
        const val TAG = "SilverTTS"
        const val INIT_TIMEOUT_MS = 5_000L

        /** 한국어 TTS 대략치(1.0 배속). 정밀할 필요 없다 — 타임아웃 여유를 잡는 용도. */
        const val BASE_CHARS_PER_SEC = 7f
        const val SPEAK_TIMEOUT_FLOOR_MS = 5_000L
        const val SPEAK_TIMEOUT_CEILING_MS = 120_000L
    }
}
