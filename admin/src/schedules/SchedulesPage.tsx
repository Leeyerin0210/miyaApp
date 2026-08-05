import { Fragment, type FormEvent, useEffect, useMemo, useState } from 'react'
import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'
import { useToast } from '../components/Toast'
import { DEFAULT_START_TIME } from './defaults'

interface ScheduleDoc {
  id: string
  date: string
  startTime?: string
  title: string
  description?: string
  category?: string
}

// 시작 시각만 비워 두지 않는다. 휴방이 아닌 날은 대개 오후 8시라, 새 일정 칸에
// 미리 넣어 두면 그대로 저장하면 되고 다른 시각이면 고치면 된다.
const EMPTY_FORM = {
  date: '', startTime: DEFAULT_START_TIME, title: '', description: '', category: '',
}

function monthLabel(date: string) {
  const [y, m] = date.split('-')
  return y && m ? `${y}년 ${Number(m)}월` : '날짜 미정'
}

export function SchedulesPage() {
  const [schedules, setSchedules] = useState<ScheduleDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [loaded, setLoaded] = useState(false)
  const { toast, showToast } = useToast()

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snapshot) => {
      setSchedules(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ScheduleDoc)))
      setLoaded(true)
    })
  }, [])

  // 스케줄은 본질적으로 연대순이므로 월 경계를 구조로 드러낸다.
  const groups = useMemo(() => {
    const out: { month: string; items: ScheduleDoc[] }[] = []
    for (const s of schedules) {
      const month = monthLabel(s.date)
      const last = out[out.length - 1]
      if (last && last.month === month) last.items.push(s)
      else out.push({ month, items: [s] })
    }
    return out
  }, [schedules])

  const today = new Date().toISOString().slice(0, 10)

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const payload = {
      date: form.date,
      title: form.title,
      description: form.description || null,
      category: form.category || null,
      startTime: form.startTime || null,
    }
    if (editingId) {
      await updateDoc(doc(db, 'schedules', editingId), payload)
      showToast('일정을 수정했습니다')
    } else {
      await addDoc(collection(db, 'schedules'), payload)
      showToast('일정을 추가했습니다')
    }
    setForm(EMPTY_FORM)
    setEditingId(null)
  }

  function startEdit(schedule: ScheduleDoc) {
    setEditingId(schedule.id)
    setForm({
      date: schedule.date,
      startTime: schedule.startTime ?? '',
      title: schedule.title,
      description: schedule.description ?? '',
      category: schedule.category ?? '',
    })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function handleDelete(id: string) {
    if (!confirm('이 일정을 삭제할까요?')) return
    await deleteDoc(doc(db, 'schedules', id))
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">스케줄</p>
          <h1>방송 스케줄</h1>
        </div>
      </div>

      <form onSubmit={handleSubmit} className="panel">
        <p className="panel-title">{editingId ? '일정 수정' : '일정 추가'}</p>
        <div className="field-grid">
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
            <span>시작 시간 · 기본 오후 8시, 비우면 휴방</span>
            <input
              type="time"
              value={form.startTime}
              onChange={(e) => setForm({ ...form, startTime: e.target.value })}
            />
          </label>
          <label className="field span-2">
            <span>제목</span>
            <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
          </label>
          <label className="field">
            <span>카테고리</span>
            <input value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} />
          </label>
          <label className="field span-full">
            <span>설명</span>
            <input
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </label>
        </div>
        <div className="inline-form" style={{ marginTop: 16 }}>
          <button className="btn btn--primary" type="submit">
            {editingId ? '수정 저장' : '일정 추가'}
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
        {loaded && schedules.length === 0 ? (
          <div className="empty">
            <strong>등록된 일정이 없습니다</strong>
            <span>위에서 첫 방송 일정을 추가하면 앱 캘린더에 바로 반영됩니다.</span>
          </div>
        ) : (
          <div className="log">
            {groups.map((group) => (
              <Fragment key={group.month}>
                <div className="log-group">{group.month}</div>
                {group.items.map((schedule) => {
                  const isOff = !schedule.startTime
                  const isPast = schedule.date < today
                  return (
                    <div
                      key={schedule.id}
                      className={`log-row${isOff || isPast ? ' is-muted' : ''}`}
                    >
                      <span className="log-stamp">{schedule.date.slice(5)}</span>
                      <span className="log-time">{schedule.startTime ?? '휴방'}</span>
                      <span className="log-title">{schedule.title}</span>
                      {schedule.category && <span className="tag">{schedule.category}</span>}
                      {schedule.description && <span className="log-sub">{schedule.description}</span>}
                      <span className="log-actions">
                        <button className="btn btn--ghost btn--sm" onClick={() => startEdit(schedule)}>
                          수정
                        </button>
                        <button className="btn btn--danger btn--sm" onClick={() => handleDelete(schedule.id)}>
                          삭제
                        </button>
                      </span>
                    </div>
                  )
                })}
              </Fragment>
            ))}
          </div>
        )}
      </div>
      {toast}
    </div>
  )
}
