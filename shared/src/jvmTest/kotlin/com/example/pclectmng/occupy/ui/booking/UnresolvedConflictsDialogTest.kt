package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.ui.OnUiThread
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 처리하지 않은 중복 경고 창(디자인 ‘NewBookingWarn’)을 창 없이 그려 본다.
 * 사용 등록 시트 안의 상태로만 뜨는 창이라 따로 그린다. UI_SNAPSHOT_DIR을 주면 PNG를 남긴다.
 */
class UnresolvedConflictsDialogTest {
    @get:Rule val ui = OnUiThread()

    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun render(name: String, pairs: List<Pair<String, String>>, reason: String, unchecked: Set<Int> = emptySet()) {
        val scene = ImageComposeScene(1600, 900, Density(1f)) {
            Box(Modifier.fillMaxSize()) { UnresolvedConflictsDialog(pairs, false, reason, {}, {}, {}, {}, unchecked = unchecked) }
        }
        try {
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty(), "$name 이(가) 그려지지 않았어요")
            out?.let { Files.write(it.resolve("$name.png"), png) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun rendersWithAndWithoutReason() {
        val one = listOf("일정 2  ↔  ‘엑셀 데이터분석 (계절)’ 정규수업" to "명신관 301 PC실 · 1월 8일 (금) 09:00–12:50 · 1회")
        render("w01-unresolved-empty", one, "")
        render("w02-unresolved-reason", one, "담당 교수 협의 완료 — 1월 8일 계절학기 수업 휴강")
        // 4건 이상이면 3건까지 보이고 '외 n건'
        render("w03-unresolved-many", (1..5).map { "일정 $it  ↔  ‘수업 $it’ 정규수업" to "명신관 30$it · 12월 ${it}일 (화) 10:00–11:00 · ${it}회" }, "합반 수업")
        // 묶음이 여럿이면 체크한 묶음에만 사유가 남는다. 체크를 끈 묶음은 처리할 중복에 남는다.
        render("w04-unresolved-partial", (1..3).map { "일정 1  ↔  ‘수업 $it’ 정규수업" to "명신관 30$it · 11월 ${18 + it}일 · 08:00–22:00 / 09:00–10:15" }, "입학시험 감독 협의", setOf(0, 2))
    }
}
