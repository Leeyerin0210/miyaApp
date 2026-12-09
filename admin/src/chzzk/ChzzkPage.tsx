import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { type Timestamp, collection, doc, getCountFromServer, onSnapshot, query, where } from 'firebase/firestore'
import { httpsCallable } from 'firebase/functions'
import { db, functions } from '../firebase'
import { useToast } from '../components/Toast'
import { daysUntil } from './format'

interface StreamerStatus {
  linkedAt?: Timestamp | null
  refreshExpiresAt?: Timestamp | null
  refreshedAt?: Timestamp | null
  linkedChannelOk?: boolean | null
  lastSubscriberSyncAt?: Timestamp | null
  lastFollowerSyncAt?: Timestamp | null
}

const REFRESH_WARN_DAYS = 7

const BANNERS: Record<string, { ok: boolean; text: string }> = {
  linked: { ok: true, text: '연동했어요' },
  wrong_account: { ok: false, text: '미야 채널 계정이 아니에요. 미야 계정으로 다시 로그인해 주세요' },
  link_failed: { ok: false, text: '연동에 실패했어요. 다시 시도해 주세요' },
}

function formatTime(ts: Timestamp | null | undefined): string {
  if (!ts) return '없음'
  return ts.toDate().toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' })
}

export function ChzzkPage() {
  const [params] = useSearchParams()
  const [status, setStatus] = useState<StreamerStatus | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [counts, setCounts] = useState<{ total: number; subscribed: number } | null>(null)
  const [linking, setLinking] = useState(false)
  const { toast, showToast } = useToast()

  useEffect(() => {
    return onSnapshot(doc(db, 'syncStatus', 'streamer'), (snap) => {
      setStatus(snap.exists() ? (snap.data() as StreamerStatus) : null)
      setLoaded(true)
    })
  }, [])

  useEffect(() => {
    const members = collection(db, 'members')
    Promise.all([
      getCountFromServer(members),
      getCountFromServer(query(members, where('subscribed', '==', true))),
    ])
      .then(([all, subs]) => setCounts({ total: all.data().count, subscribed: subs.data().count }))
      .catch(() => showToast('회원 수를 불러오지 못했어요'))
  }, [showToast])

  async function handleLink() {
    setLinking(true)
    try {
      const res = await httpsCallable<void, { url: string }>(functions, 'startStreamerLink')()
      window.location.assign(res.data.url)
    } catch (e) {
      showToast(e instanceof Error ? e.message : '연동을 시작하지 못했어요')
      setLinking(false)
    }
  }

  const bannerKey = params.get('linked') === '1' ? 'linked' : params.get('error')
  const banner = bannerKey ? BANNERS[bannerKey] : undefined

  const now = Date.now()
  const linked = status?.linkedAt != null
  const expiresAt = status?.refreshExpiresAt?.toMillis()
  const daysLeft = expiresAt != null ? daysUntil(expiresAt, now) : null
  const warn = daysLeft != null && daysLeft <= REFRESH_WARN_DAYS

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">치지직</p>
          <h1>치지직 연동</h1>
        </div>
      </div>

      {banner && (
        <div className="panel" role="status" style={{ color: banner.ok ? undefined : 'var(--danger, #c0392b)' }}>
          {banner.text}
        </div>
      )}

      <div className="panel">
        <p className="panel-title">연동 상태</p>
        {!loaded ? null : (
          <dl>
            <dt>미야 계정</dt>
            <dd>
              {linked ? '연동됨' : '연동 안 됨'}
              {linked && status?.linkedChannelOk === false && ' (채널 확인 실패)'}
            </dd>
            <dt>Refresh 만료</dt>
            <dd style={warn ? { color: 'var(--danger, #c0392b)', fontWeight: 600 } : undefined}>
              {daysLeft == null
                ? '없음'
                : daysLeft <= 0
                  ? '만료됨 — 다시 연동해 주세요'
                  : `만료까지 ${daysLeft}일${warn ? ' (곧 다시 연동해야 해요)' : ''}`}
            </dd>
            <dt>마지막 토큰 갱신</dt>
            <dd>{formatTime(status?.refreshedAt)}</dd>
            <dt>마지막 구독자 동기화</dt>
            <dd>{formatTime(status?.lastSubscriberSyncAt)}</dd>
            <dt>마지막 팔로워 동기화</dt>
            <dd>{formatTime(status?.lastFollowerSyncAt)}</dd>
          </dl>
        )}
        <div className="inline-form" style={{ marginTop: 16 }}>
          <button className="btn btn--primary" onClick={handleLink} disabled={linking}>
            미야 계정 연동
          </button>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">회원</p>
        <dl>
          <dt>전체 회원</dt>
          <dd>{counts ? `${counts.total}명` : '…'}</dd>
          <dt>구독 회원</dt>
          <dd>{counts ? `${counts.subscribed}명` : '…'}</dd>
        </dl>
      </div>
      {toast}
    </div>
  )
}
