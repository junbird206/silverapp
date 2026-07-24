package com.silverapp.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silverapp.core.voice.PipelineState
import com.silverapp.ui.theme.Amplify
import com.silverapp.ui.theme.SilverAppTheme

/**
 * 부모 쪽 대화 화면 (§6.1 "부모 쪽은 대화").
 *
 * 조작 최소화 — 이상적 조작 수 = 0 (§4.2). 화면은 상태를 크게 보여주기만 하고,
 * 상호작용은 음성으로 이뤄진다.
 */
@Composable
fun ConversationScreen(viewModel: ConversationViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    ConversationContent(state)
}

@Composable
private fun ConversationContent(state: PipelineState) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val (title, body) = state.toDisplay()
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = if (state is PipelineState.Amplified) Amplify else MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (body.isNotEmpty()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        }
    }
}

private fun PipelineState.toDisplay(): Pair<String, String> = when (this) {
    is PipelineState.Idle -> "잠시만요" to ""
    is PipelineState.Greeting -> "🗣" to text
    is PipelineState.Listening -> "듣고 있어요" to "편하게 말씀하세요"
    is PipelineState.Thinking -> "…" to filler
    is PipelineState.Speaking -> "🗣" to text
    is PipelineState.Amplified -> "⚠️ 도움을 요청할게요" to "위급 상황으로 보여요. 아드님께 알릴게요."
}

@Preview(showBackground = true)
@Composable
private fun ConversationPreview() {
    SilverAppTheme {
        ConversationContent(PipelineState.Greeting("어머니, 저 왔어요. 오늘 어떻게 지내셨어요?"))
    }
}
