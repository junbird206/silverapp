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
 */
class AndroidTextToSpeech(context: Context) : SpeechSynthesizer {

    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
    private val seq = AtomicLong(0)
    private var configured = false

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
        val done = withTimeoutOrNull(SPEAK_TIMEOUT_MS) {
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
        engine.stop()
        pending.keys.toList().forEach { pending.remove(it)?.resume(Unit) }
    }

    /** 초기화 대기 + 1회성 설정(리스너·언어). 실패하면 false. */
    private suspend fun ensureReady(options: TtsOptions): Boolean {
        val ok = withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() } ?: run {
            Log.e(TAG, "엔진 초기화 타임아웃 (${INIT_TIMEOUT_MS}ms)")
            false
        }
        if (!ok) return false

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
        const val SPEAK_TIMEOUT_MS = 20_000L
    }
}
