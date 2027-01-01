package dev.deskboard.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.deskboard.ui.LocalInk
import dev.deskboard.ui.SolidButton
import dev.deskboard.ui.T
import dev.deskboard.ui.Type

/** 설정 화면의 업데이트 칸. */
@Composable
fun UpdatePart(installed: String, enabled: Boolean, state: UpdateState, onCheck: () -> Unit, onInstall: () -> Unit) {
    val ink = LocalInk.current
    if (!enabled) {
        T("현재 버전 ${installed}. 개발용 빌드라 업데이트를 확인하지 않습니다.", Type.body, ink.dim, maxLines = 3)
        return
    }
    val message = when (state) {
        UpdateState.Idle, UpdateState.Checking -> "현재 버전 $installed"
        UpdateState.Latest -> "최신 버전입니다 ($installed)"
        is UpdateState.Available -> "새 버전 ${state.release.version} (현재 $installed)"
        is UpdateState.Downloading -> "${state.release.version} 내려받는 중"
        is UpdateState.Installing -> "설치 화면에서 확인을 눌러 주세요. 설정은 그대로 남습니다."
        is UpdateState.Failed -> when (state.trouble) {
            Trouble.Check -> "업데이트를 확인하지 못했습니다. 인터넷 연결을 확인해 주세요."
            Trouble.Download -> "내려받다가 끊겼습니다. 다시 눌러 주세요."
            Trouble.Mismatch -> "받은 파일이 릴리스와 달라 설치하지 않았습니다. 다시 받아도 같으면 GitHub에서 직접 받아 주세요."
            Trouble.Install -> "설치하지 못했습니다. 저장 공간을 확인해 주세요."
        }
    }
    val release = state.release
    Column {
        T(message, Type.body, ink.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 4)
        if (state is UpdateState.Available && state.release.notes.isNotEmpty()) {
            T(state.release.notes, Type.small, ink.dim, Modifier.padding(top = 10.dp), maxLines = 12)
        }
        val label = when {
            state is UpdateState.Checking -> "확인 중"
            state is UpdateState.Downloading -> "받는 중 ${state.percent}%"
            state is UpdateState.Installing -> "설치 대기 중"
            release != null -> "${release.version} 설치"
            else -> "업데이트 확인"
        }
        val idle = state !is UpdateState.Checking && state !is UpdateState.Downloading && state !is UpdateState.Installing
        SolidButton(label, filled = release != null, Modifier.padding(top = 14.dp).fillMaxWidth(), enabled = idle) {
            if (release != null) onInstall() else onCheck()
        }
    }
}
