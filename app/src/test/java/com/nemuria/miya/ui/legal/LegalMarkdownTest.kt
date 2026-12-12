package com.nemuria.miya.ui.legal

import org.junit.Assert.assertEquals
import org.junit.Test

class LegalMarkdownTest {
    @Test fun `주석은 버리고 제목과 문단을 나눈다`() {
        val blocks = parseLegalMarkdown(
            """
            <!--
            작성 메모
            -->

            # 미야 이용약관

            시행일: 2026년 12월 14일

            ## 제1조 (목적)

            첫 줄과
            이어지는 줄은 한 문단이다.
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                LegalBlock.Title("미야 이용약관"),
                LegalBlock.Paragraph("시행일: 2026년 12월 14일"),
                LegalBlock.Heading("제1조 (목적)"),
                LegalBlock.Paragraph("첫 줄과 이어지는 줄은 한 문단이다."),
            ),
            blocks,
        )
    }

    @Test fun `목록은 들여쓰기 단계와 번호를 지킨다`() {
        val blocks = parseLegalMarkdown(
            """
            ### 3-1. 소제목
            1. 첫째
            2. 둘째
               - 안쪽 항목
            - 바깥 항목
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                LegalBlock.SubHeading("3-1. 소제목"),
                LegalBlock.Item("1.", "첫째", level = 0),
                LegalBlock.Item("2.", "둘째", level = 0),
                LegalBlock.Item("·", "안쪽 항목", level = 1),
                LegalBlock.Item("·", "바깥 항목", level = 0),
            ),
            blocks,
        )
    }

    @Test fun `링크는 글자만 남기고 강조 표시는 지운다`() {
        val blocks = parseLegalMarkdown("자세한 내용은 [개인정보 처리방침](privacy_policy.md)에서 **꼭** 보세요.")
        assertEquals(listOf(LegalBlock.Paragraph("자세한 내용은 개인정보 처리방침에서 꼭 보세요.")), blocks)
    }
}
