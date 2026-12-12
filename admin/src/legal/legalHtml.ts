/**
 * docs/legal의 약관 마크다운을 웹 페이지 한 장으로 바꾼다.
 *
 * 앱은 같은 원본을 assets로 받아 그린다(app/.../ui/legal/LegalDocument.kt). 웹과 앱에 다른
 * 문구가 나가지 않게, 원본은 하나만 두고 양쪽이 빌드할 때 변환한다. 약관에 쓰는 문법
 * (제목 세 단계, 문단, 번호·점 목록과 중첩, 링크, 굵게)만 다룬다.
 *
 * vite.config.ts의 legalPages 플러그인이 빌드할 때 불러 privacy_policy.html,
 * terms_of_service.html을 만든다. 작성지침이 웹 게시 파일 이름을 privacy_policy로 권한다.
 */

/** 원본 파일 이름 → 웹 파일 이름. 문서끼리 가리키는 링크도 이 표로 바꾼다. */
export const LEGAL_PAGES: Record<string, string> = {
  'privacy_policy.md': 'privacy_policy.html',
  'terms_of_service.md': 'terms_of_service.html',
}

const escape = (s: string) =>
  s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

function inline(raw: string): string {
  const links: string[] = []
  const hold = (html: string) => `\uE000${links.push(html) - 1}\uE000`
  let s = raw.trim()
  s = s.replace(/\[([^\]]+)]\(([^)]*)\)/g, (_, text: string, href: string) => {
    const target = LEGAL_PAGES[href] ?? href
    return hold(`<a href="${escape(target)}">${escape(text)}</a>`)
  })
  s = s.replace(/https?:\/\/[^\s)<]+/g, (url) => hold(`<a href="${escape(url)}">${escape(url)}</a>`))
  s = escape(s)
  s = s.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/`([^`]+)`/g, '<code>$1</code>')
  return s.replace(/\uE000(\d+)\uE000/g, (_, i: string) => links[Number(i)])
}

type OpenList = { level: number; tag: 'ol' | 'ul' }

function body(markdown: string): { title: string; html: string } {
  const out: string[] = []
  const lists: OpenList[] = []
  let paragraph: string[] = []
  let title = ''
  let current = '' // 열려 있는 목록의 HTML. 목록이 끝나면 한 줄로 내보낸다.

  const flushParagraph = () => {
    if (paragraph.length) out.push(`<p>${inline(paragraph.join(' '))}</p>`)
    paragraph = []
  }
  const closeLists = () => {
    while (lists.length) current += `</li></${lists.pop()!.tag}>`
    if (!lists.length && current) {
      out.push(current)
      current = ''
    }
  }

  const lines = markdown.replace(/<!--[\s\S]*?-->/g, '').split(/\r?\n/)
  for (const raw of lines) {
    const line = raw.trimEnd()
    const item = /^(\s*)(\d+)?(\.|-)\s+(.*)$/.exec(line)
    const heading = /^(#{1,3}) (.*)$/.exec(line)
    if (!line.trim()) {
      flushParagraph()
      closeLists()
    } else if (heading) {
      flushParagraph()
      closeLists()
      const level = heading[1].length
      const text = inline(heading[2])
      if (level === 1 && !title) title = heading[2].trim()
      out.push(`<h${level}>${text}</h${level}>`)
    } else if (item && (item[2] !== undefined || item[3] === '-')) {
      flushParagraph()
      const level = Math.floor((item[1].length + 1) / 3)
      const tag: OpenList['tag'] = item[2] !== undefined ? 'ol' : 'ul'
      // 더 깊은 목록과 같은 깊이의 다른 종류 목록을 닫는다.
      while (lists.length) {
        const top = lists[lists.length - 1]
        if (top.level > level || (top.level === level && top.tag !== tag)) {
          current += `</li></${top.tag}>`
          lists.pop()
        } else break
      }
      if (!lists.length && current) {
        out.push(current)
        current = ''
      }
      const top = lists[lists.length - 1]
      if (top && top.level === level) current += '</li>'
      else {
        current += `<${tag}>`
        lists.push({ level, tag })
      }
      current += (tag === 'ol' ? `<li value="${item[2]}">` : '<li>') + inline(item[4])
    } else if (lists.length && raw.startsWith(' ') && !paragraph.length) {
      // 목록 항목이 다음 줄로 이어지면 그 항목에 붙인다.
      current += ' ' + inline(line)
    } else {
      closeLists()
      paragraph.push(line.trim())
    }
  }
  flushParagraph()
  closeLists()
  return { title, html: out.join('\n') }
}

const STYLE = `
  :root { color-scheme: light dark; }
  body { margin: 0; font-family: system-ui, -apple-system, "Apple SD Gothic Neo", "Malgun Gothic", sans-serif;
    line-height: 1.7; color: #2b2723; background: #f6f4f0; word-break: keep-all; }
  main { max-width: 760px; margin: 0 auto; padding: 32px 20px 80px; }
  h1 { font-size: 1.6rem; margin: 0 0 16px; }
  h2 { font-size: 1.2rem; margin: 36px 0 8px; }
  h3 { font-size: 1.05rem; margin: 24px 0 4px; }
  p, li { color: #4a443e; }
  ol, ul { padding-left: 1.4em; }
  a { color: #a87b2d; }
  @media (prefers-color-scheme: dark) {
    body { color: #eee8e0; background: #1c1a18; }
    p, li { color: #c9c2b8; }
    a { color: #d8ad5f; }
  }
`

/** 마크다운 한 편을 그대로 열 수 있는 HTML 문서로 바꾼다. */
export function legalHtml(markdown: string): string {
  const { title, html } = body(markdown)
  return `<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escape(title)}</title>
<style>${STYLE}</style>
</head>
<body>
<main>
${html}
</main>
</body>
</html>
`
}
