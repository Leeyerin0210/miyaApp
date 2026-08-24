import { type FormEvent, useEffect, useState } from 'react'
import {
  type Timestamp,
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  serverTimestamp,
  setDoc,
  updateDoc,
} from 'firebase/firestore'
import { db } from '../firebase'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { ImageUploader } from '../components/ImageUploader'
import { StorageImage } from '../components/StorageImage'
import { useToast } from '../components/Toast'

interface NoticeDoc {
  id: string
  title: string
  body: string
  pinned: boolean
  mainImage?: string | null
  createdAt?: Timestamp | null
}

const EMPTY_FORM = {
  title: '',
  body: '',
  pinned: false,
  mainImage: '',
}

/** 목록에 쓰는 날짜. 아직 서버 시각이 안 붙은 문서는 빈칸으로 둔다. */
function formatCreatedAt(createdAt: Timestamp | null | undefined): string {
  if (!createdAt) return '—'
  const d = createdAt.toDate()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}.${mm}.${dd}`
}

/**
 * 고정 먼저, 그다음 최신순. 앱의 sortNotices와 같은 규칙이다.
 *
 * Firestore에 정렬을 맡기면 pinned와 createdAt을 함께 거는 복합 색인이 필요하다.
 * 공지는 수백 개가 될 물건이 아니라 받아서 정렬한다.
 */
function sortNotices(notices: NoticeDoc[]): NoticeDoc[] {
  return [...notices].sort((a, b) => {
    if (a.pinned !== b.pinned) return a.pinned ? -1 : 1
    const at = a.createdAt?.toMillis() ?? 0
    const bt = b.createdAt?.toMillis() ?? 0
    return bt - at
  })
}

export function NoticesPage() {
  const [notices, setNotices] = useState<NoticeDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [loaded, setLoaded] = useState(false)
  const { toast, showToast } = useToast()

  /**
   * 아직 저장하지 않은 공지가 쓸 문서 ID.
   *
   * 이미지를 먼저 올리기 때문에 필요하다. 고정 경로에 올리면 새 공지를 만들 때마다
   * 앞 공지의 이미지를 덮어쓴다(DDaysPage가 겪었던 일이다). 추가가 끝나면 다음
   * 항목을 위해 새 ID로 갈아 끼운다.
   */
  const [draftId, setDraftId] = useState(() => doc(collection(db, 'notices')).id)
  const storageNoticeId = editingId ?? draftId

  useEffect(() => {
    // orderBy를 걸지 않는다. createdAt이 아직 없는 문서(서버 시각 반영 전)가
    // 쿼리에서 빠져 방금 만든 공지가 목록에서 사라져 보이기 때문이다.
    return onSnapshot(collection(db, 'notices'), (snapshot) => {
      setNotices(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as NoticeDoc)))
      setLoaded(true)
    })
  }, [])

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const payload = {
      title: form.title,
      body: form.body,
      pinned: form.pinned,
      mainImage: form.mainImage || null,
    }
    if (editingId) {
      // createdAt은 건드리지 않는다. 고칠 때마다 새로 찍으면 오래된 공지가
      // 맨 위로 올라온다.
      await updateDoc(doc(db, 'notices', editingId), payload)
      showToast('공지를 수정했습니다')
    } else {
      await setDoc(doc(db, 'notices', draftId), { ...payload, createdAt: serverTimestamp() })
      setDraftId(doc(collection(db, 'notices')).id)
      showToast('공지를 올렸습니다')
    }
    setForm(EMPTY_FORM)
    setEditingId(null)
  }

  function startEdit(notice: NoticeDoc) {
    setEditingId(notice.id)
    setForm({
      title: notice.title,
      body: notice.body,
      pinned: notice.pinned,
      mainImage: notice.mainImage ?? '',
    })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function handleDelete(id: string) {
    if (!confirm('이 공지를 삭제할까요?')) return
    const mainImage = notices.find((n) => n.id === id)?.mainImage
    await deleteDoc(doc(db, 'notices', id))
    await deleteStorageFileIfUnused(mainImage)
  }

  const sorted = sortNotices(notices)

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">알림</p>
          <h1>공지</h1>
        </div>
      </div>

      <form onSubmit={handleSubmit} className="panel">
        <p className="panel-title">{editingId ? '공지 수정' : '공지 올리기'}</p>
        <div className="field-grid">
          <label className="field span-2">
            <span>제목</span>
            <input
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              required
            />
          </label>
          <label className="field span-2">
            <span>본문</span>
            <textarea
              rows={6}
              value={form.body}
              placeholder="줄바꿈은 앱에서도 그대로 보입니다."
              onChange={(e) => setForm({ ...form, body: e.target.value })}
              required
            />
          </label>
          <label className="field">
            <span>이미지</span>
            <ImageUploader
              storagePath={`notices/${storageNoticeId}/main`}
              currentUrl={form.mainImage}
              onUploaded={(url) => setForm({ ...form, mainImage: url })}
            />
          </label>
          <label className="field-check span-2">
            <input
              type="checkbox"
              checked={form.pinned}
              onChange={(e) => setForm({ ...form, pinned: e.target.checked })}
            />
            맨 위에 고정
          </label>
        </div>
        <div className="inline-form" style={{ marginTop: 16 }}>
          <button className="btn btn--primary" type="submit">
            {editingId ? '수정 저장' : '공지 올리기'}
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
        {loaded && sorted.length === 0 ? (
          <div className="empty">
            <strong>올린 공지가 없습니다</strong>
            <span>업데이트나 점검처럼 유저에게 알릴 것을 여기에 올립니다.</span>
          </div>
        ) : (
          <div className="log">
            {sorted.map((notice) => (
              <div key={notice.id} className="log-row">
                <span className="log-stamp">{formatCreatedAt(notice.createdAt)}</span>
                {notice.mainImage && <StorageImage className="log-thumb" url={notice.mainImage} />}
                <span className="log-title">{notice.title}</span>
                {notice.pinned && <span className="tag">고정</span>}
                <span className="log-actions">
                  <button className="btn btn--ghost btn--sm" onClick={() => startEdit(notice)}>
                    수정
                  </button>
                  <button className="btn btn--danger btn--sm" onClick={() => handleDelete(notice.id)}>
                    삭제
                  </button>
                </span>
              </div>
            ))}
          </div>
        )}
      </div>
      {toast}
    </div>
  )
}
