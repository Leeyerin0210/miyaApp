import { type FormEvent, useEffect, useState } from 'react'
import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'
import { ImageUploader } from '../components/ImageUploader'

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

export function DDaysPage() {
  const [ddays, setDDays] = useState<DDayDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)

  useEffect(() => {
    const q = query(collection(db, 'ddays'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setDDays(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as DDayDoc)))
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
    } else {
      await addDoc(collection(db, 'ddays'), payload)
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
  }

  async function handleDelete(id: string) {
    if (!confirm('이 D-Day를 삭제할까요?')) return
    await deleteDoc(doc(db, 'ddays', id))
  }

  return (
    <div>
      <h1>D-Day</h1>
      <form onSubmit={handleSubmit} className="form-grid">
        <label>
          이모지
          <input value={form.emoji} onChange={(e) => setForm({ ...form, emoji: e.target.value })} required />
        </label>
        <label>
          제목
          <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
        </label>
        <label>
          날짜
          <input type="date" value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} required />
        </label>
        <label>
          <input
            type="checkbox"
            checked={form.repeatsYearly}
            onChange={(e) => setForm({ ...form, repeatsYearly: e.target.checked })}
          />
          매년 반복
        </label>
        <label>
          정렬 순서
          <input type="number" value={form.order} onChange={(e) => setForm({ ...form, order: Number(e.target.value) })} />
        </label>
        <label>
          이미지
          <ImageUploader
            storagePath={`ddays/${editingId ?? 'new'}/main`}
            currentUrl={form.mainImage}
            onUploaded={(url) => setForm({ ...form, mainImage: url })}
          />
        </label>
        <button type="submit">{editingId ? '수정 저장' : 'D-Day 추가'}</button>
      </form>

      <div className="item-list" style={{ marginTop: 24 }}>
        {ddays.map((dday) => (
          <div key={dday.id} className="item-row">
            {dday.mainImage && <img src={dday.mainImage} alt="" />}
            <span>{dday.emoji}</span>
            <span style={{ flex: 1 }}>{dday.title}</span>
            <span>{dday.date}</span>
            {dday.repeatsYearly && <span>매년</span>}
            <button onClick={() => startEdit(dday)}>수정</button>
            <button onClick={() => handleDelete(dday.id)}>삭제</button>
          </div>
        ))}
      </div>
    </div>
  )
}
