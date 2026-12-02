import { useEffect, useState, type FormEvent } from 'react'
import { doc, onSnapshot, serverTimestamp, setDoc } from 'firebase/firestore'
import { ref, uploadBytesResumable } from 'firebase/storage'
import { db, storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { buildStorageUrl } from '../storageUrl'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { useToast } from '../components/Toast'

/** 앱이 읽는 문서. app/.../data/repository/AppUpdateRepository.kt와 짝이다. */
interface LatestRelease {
  versionCode: number
  versionName: string
  apkUrl: string
  sha256: string
  notes: string
  required: boolean
}

const RELEASE_DOC = doc(db, 'appConfig', 'latestRelease')

async function sha256Hex(file: File): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', await file.arrayBuffer())
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
}

/**
 * 앱 업데이트 배포.
 *
 * APK를 `releases/{versionCode}/miya.apk`에 올리고 `appConfig/latestRelease`를 쓰면,
 * 앱이 켜질 때 자기 버전보다 높은지 보고 업데이트를 안내한다. 앱은 받은 파일의
 * 해시와 versionCode를 이 문서와 대조하므로 둘 다 정확해야 한다.
 */
export function ReleasesPage() {
  const { toast, showToast } = useToast()
  const [current, setCurrent] = useState<LatestRelease | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [file, setFile] = useState<File | null>(null)
  const [versionCode, setVersionCode] = useState('')
  const [versionName, setVersionName] = useState('')
  const [notes, setNotes] = useState('')
  const [required, setRequired] = useState(false)
  const [progress, setProgress] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(
    () =>
      onSnapshot(RELEASE_DOC, (snap) => {
        setCurrent(snap.exists() ? (snap.data() as LatestRelease) : null)
        setLoaded(true)
      }),
    [],
  )

  const code = Number(versionCode)
  const codeValid = Number.isInteger(code) && code > 0 && (current == null || code > current.versionCode)
  const canSubmit = file != null && codeValid && versionName.trim() !== '' && progress == null

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    if (!file || !canSubmit) return
    setError(null)
    setProgress(0)
    try {
      const sha256 = await sha256Hex(file)
      const fileRef = ref(storage, `releases/${code}/miya.apk`)
      const task = uploadBytesResumable(fileRef, file, {
        contentType: 'application/vnd.android.package-archive',
        cacheControl: STORAGE_CACHE_CONTROL,
      })
      task.on('state_changed', (s) => setProgress(s.bytesTransferred / s.totalBytes))
      await task
      const previousUrl = current?.apkUrl
      await setDoc(RELEASE_DOC, {
        versionCode: code,
        versionName: versionName.trim(),
        apkUrl: buildStorageUrl(fileRef),
        sha256,
        notes: notes.trim(),
        required,
        publishedAt: serverTimestamp(),
      })
      // 새 문서가 가리키지 않는 옛 APK는 지운다. 받는 중이던 기기는 다시 열면 새 버전을 받는다.
      await deleteStorageFileIfUnused(previousUrl, buildStorageUrl(fileRef))
      setFile(null)
      setVersionCode('')
      setVersionName('')
      setNotes('')
      setRequired(false)
      showToast(`v${versionName.trim()} 배포를 시작했습니다`)
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err))
    } finally {
      setProgress(null)
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">앱 업데이트</p>
          <h1>앱 업데이트 배포</h1>
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">지금 배포 중인 버전</p>
        {!loaded ? null : current ? (
          <div className="field-grid">
            <div className="field">
              <span>버전</span>
              <strong>
                v{current.versionName} <span className="mono">(versionCode {current.versionCode})</span>
              </strong>
            </div>
            <div className="field">
              <span>필수 여부</span>
              <strong>{current.required ? '필수' : '선택'}</strong>
            </div>
            {current.notes && (
              <div className="field span-2">
                <span>안내 문구</span>
                <p style={{ whiteSpace: 'pre-wrap', margin: 0 }}>{current.notes}</p>
              </div>
            )}
          </div>
        ) : (
          <p className="hint">아직 배포한 업데이트가 없습니다.</p>
        )}
      </div>

      <form className="panel" onSubmit={handleSubmit}>
        <p className="panel-title">새 버전 올리기</p>
        <div className="field-grid">
          <label className="field span-2">
            <span>APK 파일 (릴리스 서명)</span>
            <input
              type="file"
              accept=".apk,application/vnd.android.package-archive"
              onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            />
          </label>
          <label className="field">
            <span>versionCode</span>
            <input
              type="number"
              value={versionCode}
              placeholder={current ? `${current.versionCode + 1} 이상` : '예: 2'}
              onChange={(e) => setVersionCode(e.target.value)}
            />
          </label>
          <label className="field">
            <span>versionName</span>
            <input
              value={versionName}
              placeholder="예: 1.1.0"
              onChange={(e) => setVersionName(e.target.value)}
            />
          </label>
          <label className="field span-2">
            <span>안내 문구 (앱의 업데이트 창에 보임)</span>
            <textarea rows={4} value={notes} onChange={(e) => setNotes(e.target.value)} />
          </label>
          <label className="field-check span-2">
            <input type="checkbox" checked={required} onChange={(e) => setRequired(e.target.checked)} />
            필수 업데이트 (앱에서 &quot;나중에&quot;를 숨김)
          </label>
        </div>
        <p className="hint">
          versionCode와 versionName은 app/build.gradle.kts에 적은 값과 같아야 합니다. 앱이 받은 파일의
          버전을 대조해서 다르면 설치하지 않습니다. 지금 깔린 앱과 같은 키로 서명한 APK만 설치됩니다.
        </p>
        {versionCode !== '' && !codeValid && (
          <p className="error-text">versionCode는 지금 배포 중인 값보다 커야 합니다.</p>
        )}
        {error && <p className="error-text">배포 실패: {error}</p>}
        <button className="btn btn--primary" type="submit" disabled={!canSubmit}>
          {progress != null ? `올리는 중 ${Math.round(progress * 100)}%` : '배포하기'}
        </button>
      </form>
      {toast}
    </div>
  )
}
