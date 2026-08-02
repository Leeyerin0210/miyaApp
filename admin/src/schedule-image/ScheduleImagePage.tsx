import { useEffect, useMemo, useRef, useState } from 'react'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import { DAY_LABEL, buildWeekModel, type ScheduleInput } from './buildWeekModel'
import { loadScheduleFonts } from './loadFonts'
import { renderScheduleImage, type ArtPlacement } from './renderScheduleImage'

/** 그 주의 월요일을 구한다. 일요일이면 엿새 전이 월요일이다. */
function mondayOf(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number)
  const date = new Date(y, m - 1, d)
  const offset = (date.getDay() + 6) % 7
  date.setDate(date.getDate() - offset)
  const mm = String(date.getMonth() + 1).padStart(2, '0')
  const dd = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${mm}-${dd}`
}

export function ScheduleImagePage() {
  const [monday, setMonday] = useState(() => mondayOf(new Date().toISOString().slice(0, 10)))
  const [schedules, setSchedules] = useState<ScheduleInput[]>([])
  const [greeting, setGreeting] = useState('미야 잉간 조아!\n요즘 멘헤라가 너무\n심해서 미안해!')
  const [pictureBy, setPictureBy] = useState('PICTURE BY :                       MIYA')
  const [art, setArt] = useState<HTMLImageElement | null>(null)
  const [placement, setPlacement] = useState<ArtPlacement>({ x: 399, y: 0, scale: 1 })
  const [missing, setMissing] = useState<string[]>([])
  const [shrunk, setShrunk] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const previewRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snap) => {
      setSchedules(snap.docs.map((d) => d.data() as ScheduleInput))
    })
  }, [])

  useEffect(() => { loadScheduleFonts().then(setMissing) }, [])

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

  async function draw() {
    const { canvas, shrunk: tooLong } = await renderScheduleImage({
      model: editedModel, greeting, dateRange, pictureBy, art, artPlacement: placement,
    })
    // 내용이 같으면 이전 배열을 그대로 둔다. 매번 새 배열을 넣으면 상태가
    // 바뀐 것으로 보여 다시 그리고, 그리면 또 상태가 바뀌어 무한히 돈다.
    setShrunk((prev) => (prev.join('|') === tooLong.join('|') ? prev : tooLong))
    const host = previewRef.current
    if (!host) return
    host.replaceChildren(canvas)
    canvas.style.width = '100%'
    canvas.style.height = 'auto'
  }

  // 의존성을 명시한다. 배열을 빼면 렌더마다 다시 그리게 되고, 그리기가 상태를
  // 건드리므로 멈추지 않는다.
  useEffect(() => {
    void draw()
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
      URL.revokeObjectURL(url)
    } finally {
      setBusy(false)
    }
  }

  function pickArt(file: File | undefined) {
    if (!file) return
    const img = new Image()
    img.onload = () => setArt(img)
    img.src = URL.createObjectURL(file)
  }

  return (
    <div className="page">
      <p className="panel-title">스케줄표 이미지</p>

      {missing.length > 0 && (
        <p className="error-text">
          폰트를 불러오지 못했습니다: {missing.join(', ')}. 이대로 만들면 글꼴이 달라집니다.
        </p>
      )}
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

      <label>
        주 시작(월요일)
        <input type="date" value={monday} onChange={(e) => setMonday(mondayOf(e.target.value))} />
      </label>

      <label>
        날짜 범위
        <input value={dateRange} onChange={(e) => setDateRange(e.target.value)} />
      </label>

      <label>
        인사말 (줄바꿈 그대로 들어갑니다)
        <textarea rows={3} value={greeting} onChange={(e) => setGreeting(e.target.value)} />
      </label>

      <label>
        PICTURE BY
        <input value={pictureBy} onChange={(e) => setPictureBy(e.target.value)} />
      </label>

      <label>
        일러스트
        <input type="file" accept="image/*" onChange={(e) => pickArt(e.target.files?.[0])} />
      </label>

      <label>
        일러스트 크기 {placement.scale.toFixed(2)}배
        <input
          type="range" min="0.2" max="3" step="0.01" value={placement.scale}
          onChange={(e) => setPlacement((p) => ({ ...p, scale: Number(e.target.value) }))}
        />
      </label>
      <div className="row">
        <label>
          가로 위치
          <input type="number" value={placement.x}
            onChange={(e) => setPlacement((p) => ({ ...p, x: Number(e.target.value) }))} />
        </label>
        <label>
          세로 위치
          <input type="number" value={placement.y}
            onChange={(e) => setPlacement((p) => ({ ...p, y: Number(e.target.value) }))} />
        </label>
      </div>

      <p className="hint-text">아래 수정은 이미지에만 반영됩니다. 일정 데이터는 바뀌지 않습니다.</p>
      <table>
        <tbody>
          {editedModel.cards.map((card) => (
            <tr key={card.day}>
              <td>{DAY_LABEL[card.day]}</td>
              <td>{card.on ? 'ON' : 'OFF'}</td>
              <td>
                <input
                  value={card.title} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], title: e.target.value } }))}
                />
              </td>
              <td>
                <input
                  value={card.subtitle} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], subtitle: e.target.value } }))}
                />
              </td>
              <td>
                <input
                  value={card.time} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], time: e.target.value } }))}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <button className="btn" onClick={download} disabled={busy || missing.length > 0}>
        {busy ? '만드는 중' : 'PNG 내려받기'}
      </button>

      <div ref={previewRef} className="schedule-preview" />
    </div>
  )
}
