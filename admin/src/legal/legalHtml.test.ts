import { describe, expect, it } from 'vitest'
import { legalHtml } from './legalHtml.ts'

const body = (md: string) => {
  const html = legalHtml(md)
  return html.slice(html.indexOf('<main>') + 6, html.indexOf('</main>')).trim()
}

describe('legalHtml', () => {
  it('작성 메모 주석은 버리고 첫 제목을 문서 제목으로 쓴다', () => {
    const html = legalHtml('<!--\n비밀 메모\n-->\n\n# 미야 이용약관\n\n시행일')
    expect(html).not.toContain('비밀 메모')
    expect(html).toContain('<title>미야 이용약관</title>')
    expect(html).toContain('<html lang="ko">')
  })

  it('제목·문단·목록을 HTML로 바꾸고 번호와 중첩을 지킨다', () => {
    expect(body('## 제1조\n\n첫 줄과\n이어지는 줄\n\n1. 첫째\n2. 둘째\n   - 안쪽\n- 바깥\n\n끝')).toBe(
      [
        '<h2>제1조</h2>',
        '<p>첫 줄과 이어지는 줄</p>',
        '<ol><li value="1">첫째</li><li value="2">둘째<ul><li>안쪽</li></ul></li></ol>',
        '<ul><li>바깥</li></ul>',
        '<p>끝</p>',
      ].join('\n'),
    )
  })

  it('특수문자를 이스케이프하고, 문서 사이 링크는 웹 주소로, 바깥 주소는 링크로 바꾼다', () => {
    expect(body('a < b & [개인정보 처리방침](privacy_policy.md), **꼭** https://example.com/x 참고')).toBe(
      '<p>a &lt; b &amp; <a href="privacy_policy.html">개인정보 처리방침</a>, <strong>꼭</strong> <a href="https://example.com/x">https://example.com/x</a> 참고</p>',
    )
  })
})
