import { type FormEvent, useEffect, useState } from 'react'
import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'

interface ScheduleDoc {
  id: string
  date: string
  startTime?: string
  title: string
  description?: string
  category?: string
}

const EMPTY_FORM = { date: '', startTime: '', title: '', description: '', category: '' }

export function SchedulesPage() {
  const [schedules, setSchedules] = useState<ScheduleDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snapshot) => {
      setSchedules(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ScheduleDoc)))
    })
  }, [])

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
    } else {
      await addDoc(collection(db, 'schedules'), payload)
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
  }

  async function handleDelete(id: string) {
    if (!confirm('이 일정을 삭제할까요?')) return
    await deleteDoc(doc(db, 'schedules', id))
  }

  return (
    <div>
      <h1>방송 스케줄</h1>
      <form onSubmit={handleSubmit} className="form-grid">
        <label>
          날짜
          <input type="date" value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} required />
        </label>
        <label>
          시간 (비우면 휴방)
          <input type="time" value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })} />
        </label>
        <label>
          제목
          <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
        </label>
        <label>
          카테고리
          <input value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} />
        </label>
        <label>
          설명
          <input value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </label>
        <button type="submit">{editingId ? '수정 저장' : '일정 추가'}</button>
      </form>

      <div className="item-list" style={{ marginTop: 24 }}>
        {schedules.map((schedule) => (
          <div key={schedule.id} className="item-row">
            <span>{schedule.date}</span>
            <span>{schedule.startTime ?? '휴방'}</span>
            <span style={{ flex: 1 }}>{schedule.title}</span>
            <button onClick={() => startEdit(schedule)}>수정</button>
            <button onClick={() => handleDelete(schedule.id)}>삭제</button>
          </div>
        ))}
      </div>
    </div>
  )
}
