import { useEffect, useMemo, useRef, useState } from 'react'
import {
  addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc,
} from 'firebase/firestore'
import { db } from '../firebase'
import { DEFAULT_START_TIME } from '../schedules/defaults'
import {
  DAY_LABEL, buildWeekLabel, buildWeekModel, currentMonday, formatTime, mondayOf,
  type DayCard, type ScheduleInput,
} from './buildWeekModel'
import { loadScheduleFonts } from './loadFonts'
import {
  ART_FEATHER_DEFAULT, ART_FEATHER_MAX, BACKGROUND_BLACK, BACKGROUND_DEFAULT,
  GREETING_SIZE_DEFAULT, renderScheduleImage, type ArtPlacement,
} from './renderScheduleImage'

// 일러스트의 기본 자리. PSD에서 보이던 캐릭터 아트 레이어가 (399, 0)에 놓여 있어
// 그 값을 그대로 쓴다 — 새 그림도 대개 같은 자리에서 시작하는 것이 맞다.
const DEFAULT_ART_PLACEMENT: ArtPlacement = {
  x: 399, y: 0, scale: 1, feather: ART_FEATHER_DEFAULT,
}

export function ScheduleImagePage() {
  const [monday, setMonday] = useState(currentMonday)
  const [schedules, setSchedules] = useState<ScheduleInput[]>([])
  const [greeting, setGreeting] = useState('미야 잉간 조아!\n요즘 멘헤라가 너무\n심해서 미안해!')
  const [greetingSize, setGreetingSize] = useState(GREETING_SIZE_DEFAULT)
  const [pictureBy, setPictureBy] = useState('PICTURE BY :                       MIYA')
  const [background, setBackground] = useState(BACKGROUND_DEFAULT)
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
      // id를 함께 들고 와야 이 화면에서 고친 일정을 어느 문서에 쓸지 알 수 있다.
      setSchedules(snap.docs.map((d) => ({ id: d.id, ...(d.data() as ScheduleInput) })))
    })
  }, [])

  useEffect(() => {
    loadScheduleFonts().then((result) => {
      setMissing(result)
      setFontsChecked(true)
    })
  }, [])

  const model = useMemo(() => buildWeekModel(monday, schedules), [monday, schedules])

  // 화면에서 고친 값. 고치는 즉시 이미지에는 반영되지만 Firestore에는 저장 버튼을
  // 눌러야 들어간다. 자동으로 쓰면 카드 폭에 맞춰 문구를 줄이던 손놀림이 그대로
  // 실제 일정이 되어 앱에 잘못된 내용이 나간다 — 그래서 저장은 명시적으로만 한다.
  type DayEdit = Partial<{ title: string; subtitle: string; startTime: string; on: boolean }>
  const [edits, setEdits] = useState<Record<string, DayEdit>>({})
  useEffect(() => { setEdits({}) }, [monday])

  const editedModel = useMemo(() => ({
    ...model,
    cards: model.cards.map((c) => {
      const merged = { ...c, ...edits[c.day] }
      // 시각은 "20:00"으로 다루고 그릴 때만 "PM 08:00"으로 바꾼다.
      return { ...merged, time: merged.startTime ? formatTime(merged.startTime) : '' }
    }),
  }), [model, edits])

  /** 그 날에 손댄 것이 있나. 저장 버튼을 열지 말지 판단한다. */
  function isDirty(day: string) {
    const e = edits[day]
    if (!e) return false
    const card = model.cards.find((c) => c.day === day)
    if (!card) return false
    return (e.title ?? card.title) !== card.title
      || (e.subtitle ?? card.subtitle) !== card.subtitle
      || (e.startTime ?? card.startTime) !== card.startTime
  }

  /**
   * ON/OFF를 뒤집는다. 켜면 시각을 오후 8시로 채운다 — 휴방이 아닌 날은 대개 그
   * 시각이라, 이 버튼을 누르는 이유가 곧 그것이다. 이미 시각이 있으면 그대로 둔다.
   *
   * 이 토글은 이미지에만 반영된다. 켠 날을 실제 일정으로 만들려면 제목을 넣고
   * 저장을, 끈 날의 일정을 없애려면 삭제를 눌러야 한다 — 이 화면의 다른 편집과
   * 같은 규칙이다(패널 설명 참고).
   */
  function toggleOn(card: DayCard) {
    setEdits((s) => {
      const cur = s[card.day] ?? {}
      const next: DayEdit = card.on
        ? { ...cur, on: false }
        : { ...cur, on: true, startTime: card.startTime || DEFAULT_START_TIME }
      return { ...s, [card.day]: next }
    })
  }

  /**
   * 제목을 고친다. 일정이 없던 날에 제목을 넣으면 그 날을 켠 것으로 보고 시각도
   * 오후 8시로 채운다 — 켜지 않으면 이미지에는 OFF 카드가 그대로 나가 화면과
   * 결과가 어긋나고, 시각을 비워 두면 시각 없는 카드가 나간다.
   *
   * 시각은 손대지 않은 경우에만 채운다. 사람이 비워 둔 칸은 휴방을 뜻하므로
   * 제목을 고쳤다고 방송 시각이 되살아나서는 안 된다. 이미 문서가 있는 날도
   * 건드리지 않는다 — 그 시각은 이미 사람이 정해 둔 값이다.
   */
  function editTitle(card: DayCard, title: string) {
    setEdits((s) => {
      const cur = s[card.day] ?? {}
      const next: DayEdit = { ...cur, title }
      if (!card.id && title.trim() !== '') {
        next.on = true
        if (cur.startTime === undefined) next.startTime = DEFAULT_START_TIME
      }
      return { ...s, [card.day]: next }
    })
  }

  const [saving, setSaving] = useState('')
  const [saveError, setSaveError] = useState('')

  /**
   * 그 날의 일정을 Firestore에 쓴다. 문서가 있으면 고치고, 없으면 만든다.
   *
   * 빈 제목으로는 만들지 않는다 — 제목 없는 일정은 앱 편성표에서 빈 줄로 보인다.
   */
  async function saveDay(card: (typeof editedModel.cards)[number]) {
    if (!card.title.trim()) {
      setSaveError(`${DAY_LABEL[card.day]}요일: 제목이 비어 있어 저장하지 않았습니다.`)
      return
    }
    setSaving(card.day)
    setSaveError('')
    try {
      const payload = {
        date: card.date,
        title: card.title.trim(),
        description: card.subtitle.trim() || null,
        startTime: card.startTime || null,
      }
      if (card.id) {
        await updateDoc(doc(db, 'schedules', card.id), payload)
      } else {
        await addDoc(collection(db, 'schedules'), { ...payload, category: null })
      }
      // 저장이 끝나면 구독이 새 값을 물어 온다. 편집분을 남겨 두면 화면이 두 번
      // 바뀐 것처럼 깜빡이므로 여기서 지운다.
      setEdits((s) => ({ ...s, [card.day]: {} }))
    } catch (e) {
      setSaveError(`${DAY_LABEL[card.day]}요일 저장에 실패했습니다: ${e instanceof Error ? e.message : String(e)}`)
    } finally {
      setSaving('')
    }
  }

  /** 그 날의 일정을 지운다. 카드가 OFF가 된다. */
  async function deleteDay(card: (typeof editedModel.cards)[number]) {
    if (!card.id) return
    setSaving(card.day)
    setSaveError('')
    try {
      await deleteDoc(doc(db, 'schedules', card.id))
      setEdits((s) => ({ ...s, [card.day]: {} }))
    } catch (e) {
      setSaveError(`${DAY_LABEL[card.day]}요일 삭제에 실패했습니다: ${e instanceof Error ? e.message : String(e)}`)
    } finally {
      setSaving('')
    }
  }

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
        model: editedModel, greeting, greetingSize, dateRange, pictureBy, art,
        artPlacement: placement, background,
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
  }, [editedModel, greeting, greetingSize, dateRange, pictureBy, art, placement, background])

  async function download() {
    setBusy(true)
    try {
      const { canvas } = await renderScheduleImage({
        model: editedModel, greeting, greetingSize, dateRange, pictureBy, art,
        artPlacement: placement, background,
      })
      const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/png'))
      if (!blob) return
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `${buildWeekLabel(monday)}.png`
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
        {saveError && <p className="error-text">{saveError}</p>}
        {model.duplicateDates.length > 0 && (
          <p className="hint-text">
            {model.duplicateDates.join(', ')}에 일정이 둘 이상이라 이른 시각만 썼습니다.
          </p>
        )}
        {model.cards.every((c) => !c.on) && (
          <p className="hint-text">
            {model.cards[0].date} ~ {model.cards[6].date}에 등록된 일정이 없어 일곱 칸이 모두
            OFF로 나갑니다. 아래 표에서 바로 넣을 수 있습니다.
          </p>
        )}
        {shrunk.length > 0 && (
          <p className="hint-text">
            칸을 넘겨 글자를 줄였습니다: {shrunk.join(', ')}. 문구를 짧게 고치는 편이 낫습니다.
          </p>
        )}
      </div>

      {/*
        미리보기는 맨 위에 둔다. 아래에 있으면 일러스트 크기·위치를 만질 때 결과가
        화면 밖이라, 컨트롤이 있어도 없는 것과 같다.
      */}
      <div ref={previewRef} className="schedule-preview" />

      <div className="inline-form" style={{ margin: '12px 0 20px' }}>
        <button
          className="btn btn--primary"
          onClick={download}
          disabled={busy || !fontsChecked || missing.length > 0}
        >
          {busy ? '만드는 중' : 'PNG 내려받기'}
        </button>
        <span className="hint-text">1920 × 1080 PNG로 저장됩니다.</span>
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
          <label className="field span-2">
            <span>인사말 크기 {greetingSize.toFixed(0)}px</span>
            <input
              type="range" min="16" max="56" step="1" value={greetingSize}
              onChange={(e) => setGreetingSize(Number(e.target.value))}
            />
          </label>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">일러스트</p>
        <div className="field-grid">
          {/*
            그러데이션(base.png)은 알파가 없는 불투명 그림이라 밑에 색을 깔아 두는
            것만으로는 보이지 않는다. 색을 칠하고 그 위에 그러데이션을 곱한다 —
            흰색은 예전 그림 그대로고, 검정은 오른쪽에 허옇게 뜨던 자리를 덮는다.
          */}
          <div className="field span-2">
            <span>배경색</span>
            <div className="inline-form">
              <button
                type="button"
                className={`btn btn--sm${background === BACKGROUND_DEFAULT ? ' btn--primary' : ''}`}
                onClick={() => setBackground(BACKGROUND_DEFAULT)}
              >
                흰색
              </button>
              <button
                type="button"
                className={`btn btn--sm${background === BACKGROUND_BLACK ? ' btn--primary' : ''}`}
                onClick={() => setBackground(BACKGROUND_BLACK)}
              >
                검정
              </button>
              <input
                type="color" value={background} title="지정색"
                style={{ width: 44, height: 30, padding: 2 }}
                onChange={(e) => setBackground(e.target.value)}
              />
            </div>
          </div>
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
          {/*
            슬라이더로 끌면서 미리보기를 보는 것이 숫자를 타이핑하는 것보다 훨씬 빠르다.
            다만 슬라이더는 한 칸이 10px이라 미세 조정이 안 되므로, 옆에 숫자 칸을 함께 둔다.
            범위는 캔버스(1920×1080) 밖까지 열어 둔다 — 그림을 크게 키워 일부만 보이게
            두는 배치가 실제로 자주 쓰인다.
          */}
          <label className="field span-2">
            <span>가로 위치 {placement.x}px</span>
            <div className="inline-form">
              <input
                type="range" min="-1200" max="1920" step="10" style={{ flex: 1 }}
                value={placement.x}
                onChange={(e) => setPlacement((p) => ({ ...p, x: Number(e.target.value) }))}
              />
              <input
                className="input" type="number" style={{ width: 90 }} value={placement.x}
                onChange={(e) => setPlacement((p) => ({ ...p, x: Number(e.target.value) }))}
              />
            </div>
          </label>
          <label className="field span-2">
            <span>세로 위치 {placement.y}px</span>
            <div className="inline-form">
              <input
                type="range" min="-1200" max="1080" step="10" style={{ flex: 1 }}
                value={placement.y}
                onChange={(e) => setPlacement((p) => ({ ...p, y: Number(e.target.value) }))}
              />
              <input
                className="input" type="number" style={{ width: 90 }} value={placement.y}
                onChange={(e) => setPlacement((p) => ({ ...p, y: Number(e.target.value) }))}
              />
            </div>
          </label>
          {/*
            사진은 곱셈으로 얹히는데 배경 오른쪽이 순백이라, 사진이 끝나는 자리가
            칼로 자른 세로선으로 남는다. 가장자리 알파를 빼면 그 자리가 곧 배경색이
            되어 저절로 녹는다 — PSD에서 곱셈 레이어에 마스크를 씌우던 것과 같다.
            캔버스 밖으로 나간 변은 흐리지 않으므로, 꽉 채운 사진은 그대로 남는다.
          */}
          <label className="field span-2">
            <span>가장자리 흐림 {placement.feather}px</span>
            <input
              type="range" min="0" max={ART_FEATHER_MAX} step="10" value={placement.feather}
              onChange={(e) => setPlacement((p) => ({ ...p, feather: Number(e.target.value) }))}
            />
          </label>
          <label className="field span-2">
            <span>&nbsp;</span>
            <span className="hint-text">
              사진 경계가 배경에 녹아듭니다. 0이면 자른 듯 끝납니다.
            </span>
          </label>
          <label className="field span-full">
            <span>배치 되돌리기</span>
            <button className="btn btn--sm" onClick={() => setPlacement(DEFAULT_ART_PLACEMENT)}>
              기본 자리로
            </button>
          </label>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">요일별 일정</p>
        <p className="hint">
          고치면 이미지에는 바로 반영됩니다. <strong>저장</strong>을 눌러야 방송 스케줄에도
          들어갑니다 — 카드 폭에 맞춰 문구만 줄이고 싶을 때는 저장하지 않으면 됩니다.
          <strong>OFF</strong>를 누르면 그 날이 켜지면서 <strong>오후 8시</strong>가
          자동으로 들어갑니다 — 다른 시각이면 고치고, 휴방이면 다시 눌러 끄면 됩니다.
          비어 있는 날은 제목을 넣어도 켜집니다. 저장하면 그 날 일정이 새로 생깁니다.
        </p>
        <div className="log" style={{ marginTop: 12 }}>
          {editedModel.cards.map((card) => {
            const dirty = isDirty(card.day)
            const busyRow = saving === card.day
            return (
              <div key={card.day} className={`log-row${card.on || dirty ? '' : ' is-muted'}`}>
                <span className="log-stamp" style={{ width: 28 }}>{DAY_LABEL[card.day]}</span>
                {/*
                  누르면 그 날을 켜고 끈다. 켜면 오후 8시가 자동으로 들어간다 —
                  빈 날에 시각부터 치는 수고를 없애는 것이 이 버튼의 목적이다.
                */}
                <button
                  type="button"
                  className={`tag tag--button${card.on ? ' tag--solid' : ''}`}
                  onClick={() => toggleOn(card)}
                  title={card.on ? '눌러서 휴방으로 둡니다' : '눌러서 켜면 오후 8시가 들어갑니다'}
                >
                  {card.on ? 'ON' : 'OFF'}
                </button>
                <div className="inline-form">
                  <input
                    className="input" placeholder="제목"
                    value={card.title}
                    onChange={(e) => editTitle(card, e.target.value)}
                  />
                  <input
                    className="input" placeholder="부제"
                    value={card.subtitle}
                    onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], subtitle: e.target.value } }))}
                  />
                  <input
                    className="input" type="time" style={{ width: 130 }}
                    value={card.startTime}
                    onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], startTime: e.target.value } }))}
                  />
                  <button
                    className="btn btn--sm"
                    onClick={() => saveDay(card)}
                    disabled={busyRow || !dirty}
                  >
                    {busyRow ? '…' : '저장'}
                  </button>
                  {/*
                    일정이 없는 날에도 버튼을 자리에 둔다. 있을 때만 그리면 행마다
                    칸 수가 달라져 일곱 줄의 열이 어긋나 보인다.
                  */}
                  <button
                    className="btn btn--sm"
                    onClick={() => deleteDay(card)}
                    disabled={busyRow || !card.id}
                  >
                    삭제
                  </button>
                </div>
              </div>
            )
          })}
        </div>
      </div>

    </div>
  )
}
