import { type FormEvent, useRef, useState } from 'react'
import {
  type Timestamp,
  collection,
  doc,
  getDoc,
  getDocs,
  limit,
  query,
  where,
} from 'firebase/firestore'
import { httpsCallable } from 'firebase/functions'
import { db, functions } from '../firebase'
import { useToast } from '../components/Toast'
import { describeGrant, effectiveMonths, endOfDayKstMs, validateGrant } from './format'

interface MemberDoc {
  uid: string
  channelId: string
  subscribed: boolean
  subMonth: number
  tier: number | null
  grantedSubMonth: number | null
  grantedUntil: Timestamp | null
  grantNote: string | null
}

const EMPTY_FORM = { months: '1', date: '', note: '' }

function toMember(id: string, data: Record<string, unknown>): MemberDoc {
  return { uid: id, ...(data as Omit<MemberDoc, 'uid'>) }
}

export function MembersPage() {
  const [search, setSearch] = useState('')
  const [member, setMember] = useState<MemberDoc | null>(null)
  const [searched, setSearched] = useState(false)
  const [form, setForm] = useState(EMPTY_FORM)
  const [busy, setBusy] = useState(false)
  const { toast, showToast } = useToast()
  // 비동기 응답이 돌아왔을 때 화면에 떠 있는 회원이 아직 같은 사람인지 확인하는 용도.
  const shownUid = useRef<string | null>(null)

  function show(m: MemberDoc | null) {
    shownUid.current = m?.uid ?? null
    setMember(m)
  }

  /** 정확한 channelId 또는 uid(chzzk_…)로 한 명을 찾는다. */
  async function load(term: string): Promise<MemberDoc | null> {
    const q = term.trim()
    if (!q) return null
    if (q.startsWith('chzzk_')) {
      const snap = await getDoc(doc(db, 'members', q))
      if (snap.exists()) return toMember(snap.id, snap.data())
    }
    const res = await getDocs(query(collection(db, 'members'), where('channelId', '==', q), limit(1)))
    const d = res.docs[0]
    return d ? toMember(d.id, d.data()) : null
  }

  async function handleSearch(e: FormEvent) {
    e.preventDefault()
    try {
      show(await load(search))
      setSearched(true)
      setForm(EMPTY_FORM)
    } catch (err) {
      // 실패했는데 앞 회원이 남아 있으면 엉뚱한 사람에게 권한을 줄 수 있다.
      show(null)
      setForm(EMPTY_FORM)
      showToast(err instanceof Error ? err.message : '검색하지 못했어요')
    }
  }

  async function submitGrant(months: number, untilMs: number | null, note: string) {
    if (!member) return
    const target = member.uid
    const problem = validateGrant({ months, untilMs, note }, Date.now())
    if (problem) {
      showToast(problem)
      return
    }
    setBusy(true)
    try {
      await httpsCallable(functions, 'grantSubMonth')({
        uid: target,
        months,
        untilMs: months > 0 ? untilMs : null,
        note,
      })
      showToast(months === 0 ? '권한을 회수했어요' : '권한을 줬어요')
      const fresh = await load(target)
      // 그 사이 다른 회원을 검색했다면 덮어쓰지 않는다.
      if (shownUid.current === target) show(fresh)
    } catch (err) {
      showToast(err instanceof Error ? err.message : '권한을 바꾸지 못했어요')
    } finally {
      setBusy(false)
    }
  }

  function handleGrant(e: FormEvent) {
    e.preventDefault()
    const months = Number(form.months)
    const untilMs = endOfDayKstMs(form.date)
    if (form.months.trim() === '') {
      showToast('개월수를 입력해 주세요')
      return
    }
    if (months > 0 && form.date === '') {
      showToast('만료일을 골라 주세요')
      return
    }
    if (months > 0 && untilMs === null) {
      showToast('만료일을 확인해 주세요')
      return
    }
    void submitGrant(months, untilMs, form.note)
  }

  const now = Date.now()
  const grantedUntilMs = member?.grantedUntil?.toMillis() ?? null

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">치지직</p>
          <h1>회원 권한</h1>
        </div>
      </div>

      <form onSubmit={handleSearch} className="panel">
        <p className="panel-title">회원 찾기</p>
        <div className="inline-form">
          <input
            value={search}
            placeholder="치지직 채널 ID 또는 chzzk_…"
            onChange={(e) => setSearch(e.target.value)}
            required
          />
          <button className="btn btn--primary" type="submit" disabled={busy}>
            검색
          </button>
        </div>
      </form>

      {searched && !member && (
        <div className="empty">
          <strong>회원을 찾지 못했어요</strong>
          <span>채널 ID는 정확히 일치해야 해요. 앱에서 한 번 로그인한 사람만 있어요.</span>
        </div>
      )}

      {member && (
        <>
          <div className="panel">
            <p className="panel-title">회원 정보</p>
            <dl>
              <dt>uid</dt>
              <dd>{member.uid}</dd>
              <dt>채널 ID</dt>
              <dd>{member.channelId}</dd>
              <dt>구독</dt>
              <dd>{member.subscribed ? `구독 중${member.tier != null ? ` (${member.tier}티어)` : ''}` : '구독 안 함'}</dd>
              <dt>실제 개월수</dt>
              <dd>{member.subMonth}개월</dd>
              <dt>권한</dt>
              <dd>{describeGrant({ ...member, grantedUntilMs, grantNote: member.grantNote }, now)}</dd>
              <dt>유효 개월수</dt>
              <dd>
                <strong>{effectiveMonths({ ...member, grantedUntilMs }, now)}개월</strong>
              </dd>
            </dl>
          </div>

          <form onSubmit={handleGrant} className="panel">
            <p className="panel-title">권한 주기</p>
            <div className="field-grid">
              <label className="field">
                <span>개월수 (0~120)</span>
                <input
                  type="number"
                  min={0}
                  max={120}
                  step={1}
                  value={form.months}
                  onChange={(e) => setForm({ ...form, months: e.target.value })}
                />
              </label>
              <label className="field">
                <span>만료일 (한국 시각, 그날 끝까지)</span>
                <input
                  type="date"
                  value={form.date}
                  onChange={(e) => setForm({ ...form, date: e.target.value })}
                />
              </label>
              <label className="field span-2">
                <span>사유 (200자 이내)</span>
                <input
                  value={form.note}
                  maxLength={200}
                  onChange={(e) => setForm({ ...form, note: e.target.value })}
                />
              </label>
            </div>
            <div className="inline-form" style={{ marginTop: 16 }}>
              <button className="btn btn--primary" type="submit" disabled={busy}>
                권한 주기
              </button>
              <button
                className="btn btn--danger"
                type="button"
                disabled={busy}
                onClick={() => void submitGrant(0, null, '')}
              >
                회수
              </button>
            </div>
          </form>
        </>
      )}
      {toast}
    </div>
  )
}
