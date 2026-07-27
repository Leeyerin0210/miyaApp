import { type FormEvent, useEffect, useState } from 'react'
import { collection, deleteDoc, doc, onSnapshot, orderBy, query, setDoc, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { ImageUploader } from '../components/ImageUploader'
import { useToast } from '../components/Toast'

interface DDayDoc {
  id: string
  emoji: string
  title: string
  date: string
  repeatsYearly: boolean
  mainImage?: string
  order: number
}

const EMPTY_FORM = { emoji: '', title: '', date: '', repeatsYearly: false, order: 0, mainImage: '' }

/**
 * 남은 날짜 계산. 이 페이지의 이름이 D-Day인데 정작 D-N을 보여주지 않으면
 * 관리자가 머릿속으로 매번 빼야 한다. 매년 반복인 항목은 다음 기념일 기준.
 */
function daysUntil(dateStr: string, repeatsYearly: boolean): number | null {
  const [y, m, d] = dateStr.split('-').map(Number)
  if (!y || !m || !d) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  let target = new Date(y, m - 1, d)
  if (repeatsYearly) {
    target = new Date(today.getFullYear(), m - 1, d)
    if (target.getTime() < today.getTime()) target = new Date(today.getFullYear() + 1, m - 1, d)
  }
  return Math.round((target.getTime() - today.getTime()) / 86400000)
}

function ddayLabel(n: number | null): string {
  if (n === null) return '—'
  if (n === 0) return 'D-DAY'
  return n > 0 ? `D-${n}` : `D+${-n}`
}

export function DDaysPage() {
  const [ddays, setDDays] = useState<DDayDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [loaded, setLoaded] = useState(false)
  const { toast, showToast } = useToast()

  /**
   * 아직 저장하지 않은 D-Day가 쓸 문서 ID.
   *
   * 예전에는 ID가 없는 동안 이미지를 `ddays/new/main.{확장자}`에 올려서, 새 항목을
   * 만들 때마다 앞 항목의 이미지를 덮어썼다. 문서를 쓰지 않고 ID만 미리 뽑아
   * 업로드 경로에 쓴다. 이 폼은 추가·수정에 함께 쓰이므로 추가가 끝나면 다음
   * 항목을 위해 새 ID로 갈아 끼운다.
   */
  const [draftId, setDraftId] = useState(() => doc(collection(db, 'ddays')).id)
  const storageDDayId = editingId ?? draftId

  useEffect(() => {
    const q = query(collection(db, 'ddays'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setDDays(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as DDayDoc)))
      setLoaded(true)
    })
  }, [])

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const payload = {
      emoji: form.emoji,
      title: form.title,
      date: form.date,
      repeatsYearly: form.repeatsYearly,
      order: form.order,
      mainImage: form.mainImage || null,
    }
    if (editingId) {
      await updateDoc(doc(db, 'ddays', editingId), payload)
      showToast('D-Day를 수정했습니다')
    } else {
      // 이미지가 이미 draftId 경로에 올라가 있으므로 그 ID로 문서를 만든다.
      await setDoc(doc(db, 'ddays', draftId), payload)
      setDraftId(doc(collection(db, 'ddays')).id)
      showToast('D-Day를 추가했습니다')
    }
    setForm(EMPTY_FORM)
    setEditingId(null)
  }

  function startEdit(dday: DDayDoc) {
    setEditingId(dday.id)
    setForm({
      emoji: dday.emoji,
      title: dday.title,
      date: dday.date,
      repeatsYearly: dday.repeatsYearly,
      order: dday.order,
      mainImage: dday.mainImage ?? '',
    })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function handleDelete(id: string) {
    if (!confirm('이 D-Day를 삭제할까요?')) return
    const mainImage = ddays.find((d) => d.id === id)?.mainImage
    await deleteDoc(doc(db, 'ddays', id))
    await deleteStorageFileIfUnused(mainImage)
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">기념일</p>
          <h1>D-Day</h1>
        </div>
      </div>

      <form onSubmit={handleSubmit} className="panel">
        <p className="panel-title">{editingId ? 'D-Day 수정' : 'D-Day 추가'}</p>
        <div className="field-grid">
          <label className="field">
            <span>이모지</span>
            <input
              value={form.emoji}
              placeholder="🎂"
              onChange={(e) => setForm({ ...form, emoji: e.target.value })}
              required
            />
          </label>
          <label className="field span-2">
            <span>제목</span>
            <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
          </label>
          <label className="field">
            <span>날짜</span>
            <input
              type="date"
              value={form.date}
              onChange={(e) => setForm({ ...form, date: e.target.value })}
              required
            />
          </label>
          <label className="field">
            <span>정렬 순서</span>
            <input
              type="number"
              value={form.order}
              onChange={(e) => setForm({ ...form, order: Number(e.target.value) })}
            />
          </label>
          <label className="field">
            <span>이미지</span>
            <ImageUploader
              storagePath={`ddays/${storageDDayId}/main`}
              currentUrl={form.mainImage}
              onUploaded={(url) => setForm({ ...form, mainImage: url })}
            />
          </label>
          <label className="field-check span-2">
            <input
              type="checkbox"
              checked={form.repeatsYearly}
              onChange={(e) => setForm({ ...form, repeatsYearly: e.target.checked })}
            />
            매년 반복
          </label>
        </div>
        <div className="inline-form" style={{ marginTop: 16 }}>
          <button className="btn btn--primary" type="submit">
            {editingId ? '수정 저장' : 'D-Day 추가'}
          </button>
          {editingId && (
            <button
              className="btn btn--ghost"
              type="button"
              onClick={() => {
                setEditingId(null)
                setForm(EMPTY_FORM)
              }}
            >
              취소
            </button>
          )}
        </div>
      </form>

      <div style={{ marginTop: 28 }}>
        {loaded && ddays.length === 0 ? (
          <div className="empty">
            <strong>등록된 D-Day가 없습니다</strong>
            <span>생일이나 데뷔일처럼 앱에서 함께 세고 싶은 날을 추가해보세요.</span>
          </div>
        ) : (
          <div className="log">
            {ddays.map((dday) => {
              const remaining = daysUntil(dday.date, dday.repeatsYearly)
              const isPast = remaining !== null && remaining < 0
              return (
                <div key={dday.id} className={`log-row${isPast ? ' is-muted' : ''}`}>
                  <span className="log-stamp">
                    {remaining === 0 ? <em>D-DAY</em> : ddayLabel(remaining)}
                  </span>
                  {dday.mainImage ? (
                    <img className="log-thumb" src={dday.mainImage} alt="" />
                  ) : (
                    <span className="log-thumb log-thumb--emoji">{dday.emoji}</span>
                  )}
                  <span className="log-title">{dday.title}</span>
                  <span className="mono">{dday.date}</span>
                  {dday.repeatsYearly && <span className="tag">매년</span>}
                  <span className="log-actions">
                    <button className="btn btn--ghost btn--sm" onClick={() => startEdit(dday)}>
                      수정
                    </button>
                    <button className="btn btn--danger btn--sm" onClick={() => handleDelete(dday.id)}>
                      삭제
                    </button>
                  </span>
                </div>
              )
            })}
          </div>
        )}
      </div>
      {toast}
    </div>
  )
}
