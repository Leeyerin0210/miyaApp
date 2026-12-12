package com.nemuria.miya.ui.legal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 앱에서 보여 주는 약관 문서.
 *
 * 원본은 `docs/legal`의 마크다운 하나뿐이다. 빌드할 때 `copyLegalDocs` 태스크가 assets의
 * `legal/`로 옮긴다(app/build.gradle.kts). 앱과 웹에 다른 문구가 나가지 않게 하려는 것이다.
 */
enum class LegalDoc(val asset: String, val title: String) {
    Terms("legal/terms_of_service.md", "이용약관"),
    Privacy("legal/privacy_policy.md", "개인정보 처리방침"),
}

/** 약관 마크다운을 화면에 그릴 단위로 나눈 것. 약관에 쓰는 문법만 다룬다. */
sealed interface LegalBlock {
    data class Title(val text: String) : LegalBlock
    data class Heading(val text: String) : LegalBlock
    data class SubHeading(val text: String) : LegalBlock
    data class Paragraph(val text: String) : LegalBlock
    data class Item(val marker: String, val text: String, val level: Int) : LegalBlock
}

private val CommentRegex = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
private val ItemRegex = Regex("""^(\s*)(\d+\.|-)\s+(.*)$""")
private val LinkRegex = Regex("""\[([^\]]+)]\([^)]*\)""")
private val BoldRegex = Regex("""\*\*(.+?)\*\*""")
private val CodeRegex = Regex("`([^`]+)`")

private fun inline(text: String): String =
    text.replace(LinkRegex, "$1").replace(BoldRegex, "$1").replace(CodeRegex, "$1").trim()

/**
 * `docs/legal`의 마크다운을 [LegalBlock]으로 바꾼다.
 *
 * HTML 주석(작성 메모)은 버린다. 링크는 글자만 남긴다 — 문서끼리 가리키는 상대 경로는
 * 앱에서 열 수 없고, 바깥 주소는 본문에 그대로 적혀 있다.
 */
fun parseLegalMarkdown(markdown: String): List<LegalBlock> {
    val blocks = mutableListOf<LegalBlock>()
    val paragraph = mutableListOf<String>()
    fun flush() {
        if (paragraph.isNotEmpty()) blocks += LegalBlock.Paragraph(inline(paragraph.joinToString(" ")))
        paragraph.clear()
    }
    for (raw in markdown.replace(CommentRegex, "").lines()) {
        val line = raw.trimEnd()
        val item = ItemRegex.find(line)
        when {
            line.isBlank() -> flush()
            line.startsWith("### ") -> { flush(); blocks += LegalBlock.SubHeading(inline(line.drop(4))) }
            line.startsWith("## ") -> { flush(); blocks += LegalBlock.Heading(inline(line.drop(3))) }
            line.startsWith("# ") -> { flush(); blocks += LegalBlock.Title(inline(line.drop(2))) }
            item != null -> {
                flush()
                val (indent, marker, text) = item.destructured
                blocks += LegalBlock.Item(
                    marker = if (marker == "-") "·" else marker,
                    text = inline(text),
                    level = (indent.length + 1) / 3,
                )
            }
            // 목록 항목이 다음 줄로 이어지면 그 항목에 붙인다.
            raw.startsWith(" ") && paragraph.isEmpty() && blocks.lastOrNull() is LegalBlock.Item -> {
                val last = blocks.removeAt(blocks.lastIndex) as LegalBlock.Item
                blocks += last.copy(text = last.text + " " + inline(line))
            }
            else -> paragraph += line.trim()
        }
    }
    flush()
    return blocks
}

@Composable
fun LegalDocumentScreen(doc: LegalDoc, onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current
    val blocks by produceState(emptyList<LegalBlock>(), doc) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(doc.asset).bufferedReader().use { it.readText() } }
                .map(::parseLegalMarkdown)
                .getOrElse { listOf(LegalBlock.Paragraph("문서를 열지 못했어요. nemuriamiya@gmail.com 으로 문의해 주세요.")) }
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        item {
            MiyaTopBar(title = doc.title, onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(TopBarGap))
        }
        items(blocks) { block ->
            val pad = Modifier.padding(horizontal = 20.dp)
            when (block) {
                // 문서 제목은 상단바 제목과 겹치므로 그리지 않는다.
                is LegalBlock.Title -> Unit
                is LegalBlock.Heading -> Text(
                    block.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                    modifier = pad.padding(top = 24.dp, bottom = 8.dp),
                )
                is LegalBlock.SubHeading -> Text(
                    block.text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                    modifier = pad.padding(top = 16.dp, bottom = 4.dp),
                )
                is LegalBlock.Paragraph -> Text(
                    block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    modifier = pad.padding(vertical = 4.dp),
                )
                is LegalBlock.Item -> Row(pad.padding(start = (block.level * 16).dp, top = 2.dp, bottom = 2.dp)) {
                    Text(block.marker, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                    Spacer(Modifier.width(6.dp))
                    Text(block.text, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

/** 설정 밖(첫 실행 화면 등)에서 문서를 전체 화면으로 띄운다. */
@Composable
fun LegalDocumentDialog(doc: LegalDoc, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        LegalDocumentScreen(doc = doc, onBack = onDismiss)
    }
}
