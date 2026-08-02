import { useEffect, useMemo, useRef, useState } from 'react'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import { DAY_LABEL, buildWeekModel, currentMonday, mondayOf, type ScheduleInput } from './buildWeekModel'
import { loadScheduleFonts } from './loadFonts'
import { renderScheduleImage, type ArtPlacement } from './renderScheduleImage'

// 일러스트의 기본 자리. PSD에서 보이던 캐릭터 아트 레이어가 (399, 0)에 놓여 있어
// 그 값을 그대로 쓴다 — 새 그림도 대개 같은 자리에서 시작하는 것이 맞다.
const DEFAULT_ART_PLACEMENT: ArtPlacement = { x: 399, y: 0, scale: 1 }

export function ScheduleImagePage() {
  const [monday, setMonday] = useState(currentMonday)
  const [schedules, setSchedules] = useState<ScheduleInput[]>([])
  const [greeting, setGreeting] = useState('미야 잉간 조아!\n요즘 멘헤라가 너무\n심해서 미안해!')
  const [pictureBy, setPictureBy] = useState('PICTURE BY :                       MIYA')
  const [art, setArt] = useState<HTMLImageElement | null>(null)
  const [artError, setArtError] = useState('')
  const [placement, setPlacement] = useState<ArtPlacement>(DEFAULT_ART_PLACEMENT)
  const [missing, setMissing] = useState<string[]>([])
  // 폰트 확인이 끝나기 전에는 "문제없음"이 아니라 "아직 모름"이어야 한다. document.fonts.load는
  // 실제 폰트 파일을 받아 오는 비동기 작업이라, missing을 빈 배열로 시작하면 그 사이에
  // 다운로드 버튼이 잠깐 열려 버린다.
  const [fontsChecked, setFontsChecked] = useState(false)
  const [shrunk, setShrunk] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const previewRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snap) => {
      setSchedules(snap.docs.map((d) => d.data() as ScheduleInput))
    })
  }, [])

  useEffect(() => {
    loadScheduleFonts().then((result) => {
      setMissing(result)
      setFontsChecked(true)
    })
  }, [])

  const model = useMemo(() => buildWeekModel(monday, schedules), [monday, schedules])
  // 카드 텍스트는 화면에서 고칠 수 있다. 다만 이미지에만 반영하고 Firestore에는
  // 쓰지 않는다 — 카드 폭에 맞춰 문구를 줄이는 일 때문에 실제 일정이 바뀌면
  // 앱에 잘못된 내용이 나간다.
  const [edits, setEdits] = useState<Record<string, Partial<{ title: string; subtitle: string; time: string }>>>({})
  useEffect(() => { setEdits({}) }, [monday])

  const editedModel = useMemo(() => ({
    ...model,
    cards: model.cards.map((c) => ({ ...c, ...edits[c.day] })),
  }), [model, edits])

  const [dateRange, setDateRange] = useState(model.dateRange)
  useEffect(() => { setDateRange(model.dateRange) }, [model.dateRange])

  // 의존성을 명시한다. 배열을 빼면 렌더마다 다시 그리게 되고, 그리기가 상태를
  // 건드리므로 멈추지 않는다.
  //
  // draw는 비동기라 그리는 도중에 값이 또 바뀌면 이펙트가 다시 실행된다. 그때 먼저
  // 시작한 그리기가 나중에 끝나면 새 화면 위에 낡은 그림을 덮어씌운다 — stale 플래그로
  // "내가 최신 실행이 아니면 아무것도 하지 않는다"를 강제한다. cleanup에서 표시해 두는
  // 것이 가장 자연스럽다: 다음 실행이 시작되거나 컴포넌트가 사라질 때 호출되기 때문이다.
  useEffect(() => {
    let stale = false

    async function draw() {
      const { canvas, shrunk: tooLong } = await renderScheduleImage({
        model: editedModel, greeting, dateRange, pictureBy, art, artPlacement: placement,
      })
      if (stale) return
      // 내용이 같으면 이전 배열을 그대로 둔다. 매번 새 배열을 넣으면 상태가
      // 바뀐 것으로 보여 다시 그리고, 그리면 또 상태가 바뀌어 무한히 돈다.
      setShrunk((prev) => (prev.join('|') === tooLong.join('|') ? prev : tooLong))
      const host = previewRef.current
      if (!host) return
      host.replaceChildren(canvas)
      canvas.style.width = '100%'
      canvas.style.height = 'auto'
    }

    void draw()
    return () => { stale = true }
  }, [editedModel, greeting, dateRange, pictureBy, art, placement])

  async function download() {
    setBusy(true)
    try {
      const { canvas } = await renderScheduleImage({
        model: editedModel, greeting, dateRange, pictureBy, art, artPlacement: placement,
      })
      const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/png'))
      if (!blob) return
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `미야_스케줄표_${monday}.png`
      a.click()
      // 바로 해제하면 브라우저가 blob을 읽기 전에 URL이 사라져 빈 파일로 끝나는
      // 경우가 있다(브라우저마다 다르다). 다음 틱으로 미룬다.
      setTimeout(() => URL.revokeObjectURL(url), 0)
    } finally {
      setBusy(false)
    }
  }

  function pickArt(file: File | undefined) {
    if (!file) return
    const img = new Image()
    const url = URL.createObjectURL(file)
    img.onload = () => {
      setArtError('')
      setArt(img)
      // 디코드된 비트맵은 img 객체가 들고 있으므로, 로드가 끝나면 blob URL은 필요 없다.
      // 여기서 정리하지 않으면 다시 고를 때마다 이전 URL이 탭이 살아있는 내내 남는다.
      URL.revokeObjectURL(url)
    }
    // 브라우저가 못 여는 형식이거나 파일이 깨졌으면 onload가 아예 오지 않는다.
    // 알려 주지 않으면 아무 일도 일어나지 않은 것처럼 보이고, URL도 그대로 샌다.
    img.onerror = () => {
      setArtError(`${file.name}을(를) 이미지로 읽지 못했습니다. 다른 파일을 골라 주세요.`)
      URL.revokeObjectURL(url)
    }
    img.src = url
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">스케줄</p>
          <h1>스케줄표 이미지</h1>
        </div>
      </div>

      <div className="notice-stack">
        {!fontsChecked && (
          <p className="hint-text">폰트를 확인하는 중입니다…</p>
        )}
        {fontsChecked && missing.length > 0 && (
          <p className="error-text">
            폰트를 불러오지 못했습니다: {missing.join(', ')}. 이대로 만들면 글꼴이 달라집니다.
          </p>
        )}
        {artError && <p className="error-text">{artError}</p>}
        {model.duplicateDates.length > 0 && (
          <p className="hint-text">
            {model.duplicateDates.join(', ')}에 일정이 둘 이상이라 이른 시각만 썼습니다.
          </p>
        )}
        {model.cards.every((c) => !c.on) && (
          <p className="hint-text">
            이 주에는 일정이 없습니다. 일곱 칸이 모두 OFF로 나갑니다.
          </p>
        )}
        {shrunk.length > 0 && (
          <p className="hint-text">
            칸을 넘겨 글자를 줄였습니다: {shrunk.join(', ')}. 문구를 짧게 고치는 편이 낫습니다.
          </p>
        )}
      </div>

      <div className="panel">
        <p className="panel-title">영수증</p>
        <div className="field-grid">
          <label className="field">
            <span>주 시작 · 월요일</span>
            <input
              type="date"
              value={monday}
              onChange={(e) => {
                // 날짜 입력은 비울 수 있다. 그때는 이전 주를 그대로 둔다 —
                // 빈 값으로 계산하면 "NaN-NaN-NaN"이 이미지에 그대로 박힌다.
                const next = mondayOf(e.target.value)
                if (next) setMonday(next)
              }}
            />
          </label>
          <label className="field">
            <span>날짜 범위</span>
            <input value={dateRange} onChange={(e) => setDateRange(e.target.value)} />
          </label>
          <label className="field span-2">
            <span>PICTURE BY</span>
            <input value={pictureBy} onChange={(e) => setPictureBy(e.target.value)} />
          </label>
          <label className="field span-full">
            <span>인사말 · 줄바꿈 그대로 들어갑니다</span>
            <textarea rows={3} value={greeting} onChange={(e) => setGreeting(e.target.value)} />
          </label>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">일러스트</p>
        <div className="field-grid">
          <label className="field">
            <span>그림 파일</span>
            <div className="uploader">
              <span className="btn btn--sm uploader-btn">
                {art ? '교체' : '파일 선택'}
                <input type="file" accept="image/*" onChange={(e) => pickArt(e.target.files?.[0])} />
              </span>
            </div>
          </label>
          <label className="field">
            <span>크기 {placement.scale.toFixed(2)}배</span>
            <input
              type="range" min="0.2" max="3" step="0.01" value={placement.scale}
              onChange={(e) => setPlacement((p) => ({ ...p, scale: Number(e.target.value) }))}
            />
          </label>
          <label className="field">
            <span>가로 위치</span>
            <input type="number" value={placement.x}
              onChange={(e) => setPlacement((p) => ({ ...p, x: Number(e.target.value) }))} />
          </label>
          <label className="field">
            <span>세로 위치</span>
            <input type="number" value={placement.y}
              onChange={(e) => setPlacement((p) => ({ ...p, y: Number(e.target.value) }))} />
          </label>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">요일별 문구</p>
        <p className="hint">아래 수정은 이미지에만 반영됩니다. 일정 데이터는 바뀌지 않습니다.</p>
        <div className="log" style={{ marginTop: 12 }}>
          {editedModel.cards.map((card) => (
            <div key={card.day} className={`log-row${card.on ? '' : ' is-muted'}`}>
              <span className="log-stamp" style={{ width: 28 }}>{DAY_LABEL[card.day]}</span>
              <span className={`tag${card.on ? ' tag--solid' : ''}`}>{card.on ? 'ON' : 'OFF'}</span>
              <div className="inline-form">
                <input
                  className="input" placeholder="제목"
                  value={card.title} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], title: e.target.value } }))}
                />
                <input
                  className="input" placeholder="부제"
                  value={card.subtitle} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], subtitle: e.target.value } }))}
                />
                <input
                  className="input" placeholder="시간"
                  value={card.time} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], time: e.target.value } }))}
                />
              </div>
            </div>
          ))}
        </div>
      </div>

      <div className="inline-form" style={{ marginTop: 16 }}>
        <button
          className="btn btn--primary"
          onClick={download}
          disabled={busy || !fontsChecked || missing.length > 0}
        >
          {busy ? '만드는 중' : 'PNG 내려받기'}
        </button>
        <span className="hint-text">1920 × 1080 PNG로 저장됩니다.</span>
      </div>

      <div ref={previewRef} className="schedule-preview" />
    </div>
  )
}
