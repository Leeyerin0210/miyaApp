import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  addDoc,
  query,
  setDoc,
  where,
} from 'firebase/firestore'
import { db } from '../firebase'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { ImageUploader } from '../components/ImageUploader'
import { VideoUploader } from '../components/VideoUploader'
import { VideoFocusModal } from '../components/VideoFocusModal'
import { StorageMedia } from '../components/StorageMedia'
import { ColorPickerField } from '../components/ColorPickerField'
import { useToast } from '../components/Toast'
import { ThemePreview } from './ThemePreview'
import {
  EMPTY_THEME,
  generateCode,
  normalizeTheme,
  type CodeDoc,
  type ThemeDoc,
} from './types'

interface VoiceDoc {
  id: string
  themeId: string
  name: string
  audioUrl: string
}

interface VideoDoc {
  id: string
  themeId: string
  name: string
  videoUrl: string
  durationSec: number
  /** 화면에 채울 때 가운데에 둘 지점. 없으면 가운데로 읽는다. */
  focusX?: number
  focusY?: number
}

export function ThemeEditPage() {
  const { themeId } = useParams()
  const isNew = !themeId
  const navigate = useNavigate()
  const { toast, showToast } = useToast()
  const [theme, setTheme] = useState<Omit<ThemeDoc, 'id'>>(EMPTY_THEME)
  const [voices, setVoices] = useState<VoiceDoc[]>([])
  const [videos, setVideos] = useState<VideoDoc[]>([])
  const [focusEditing, setFocusEditing] = useState<VideoDoc | null>(null)
  const [newVideoName, setNewVideoName] = useState('')
  const [newVoiceName, setNewVoiceName] = useState('')
  const [newCode, setNewCode] = useState('')
  const [codes, setCodes] = useState<CodeDoc[]>([])
  const [saving, setSaving] = useState(false)
  const isVoicePack = theme.kind === 'voicePack'

  /**
   * 아직 저장하지 않은 테마가 쓸 문서 ID.
   *
   * 예전에는 ID가 없는 동안 이미지를 `themes/new/main.{확장자}`에 올렸다. 그래서
   * 새 테마를 만들 때마다 같은 경로에 썼고, 확장자까지 같으면 앞서 만든 테마의
   * 이미지를 조용히 덮어썼다. Firestore는 문서를 쓰지 않고도 ID를 미리 뽑을 수
   * 있으므로, 폼을 여는 순간 ID를 정해 두고 업로드 경로에도 그걸 쓴다.
   */
  const [draftId] = useState(() => doc(collection(db, 'themes')).id)
  const storageThemeId = themeId ?? draftId

  useEffect(() => {
    if (!themeId) return
    getDoc(doc(db, 'themes', themeId)).then((snap) => {
      // 옛 문서는 unlockMethod·kind가 비어 있다. 채워서 들고 있다가 저장 때 정규화한다.
      if (snap.exists()) setTheme(normalizeTheme(snap.data() as Partial<ThemeDoc>))
    })
    getDocs(query(collection(db, 'codes'), where('themeId', '==', themeId))).then((snap) => {
      setCodes(snap.docs.map((d) => ({ id: d.id, ...d.data() }) as CodeDoc))
    })
    const q = query(collection(db, 'voices'), where('themeId', '==', themeId))
    getDocs(q).then((snap) => {
      setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
    })
    const vq = query(collection(db, 'videos'), where('themeId', '==', themeId))
    getDocs(vq).then((snap) => {
      setVideos(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VideoDoc)))
    })
  }, [themeId])

  async function handleSave() {
    setSaving(true)
    try {
      if (isNew) {
        // addDoc이 아니라 미리 뽑아 둔 draftId로 쓴다. 이미지가 이미 그 ID의
        // 경로에 올라가 있으므로 문서 ID가 달라지면 서로 어긋난다.
        await setDoc(doc(db, 'themes', draftId), theme)
        navigate(`/themes/${draftId}`)
      } else {
        await setDoc(doc(db, 'themes', themeId!), theme, { merge: true })
        await syncAssetUnlockMethod(themeId!, theme.unlockMethod)
        showToast('테마를 저장했습니다')
      }
    } finally {
      setSaving(false)
    }
  }

  /**
   * 테마의 개방 방식을 그 테마의 목소리·영상 문서에도 복사한다.
   *
   * Storage 규칙은 에셋 파일을 판정할 때 테마 문서를 짚지 않는다 — Firestore를
   * 두 번까지만 볼 수 있어 에셋 문서에서 바로 읽어야 한다(storage.rules 주석).
   * 그래서 여기서 갱신하지 않으면 무료로 바꾼 테마의 파일이 계속 막히고,
   * 반대로 잠근 테마의 파일이 계속 열린다.
   */
  async function syncAssetUnlockMethod(id: string, unlockMethod: ThemeDoc['unlockMethod']) {
    for (const name of ['voices', 'videos']) {
      const snap = await getDocs(query(collection(db, name), where('themeId', '==', id)))
      await Promise.all(
        snap.docs
          .filter((d) => d.get('unlockMethod') !== unlockMethod)
          .map((d) => setDoc(d.ref, { unlockMethod }, { merge: true })),
      )
    }
  }

  async function handleDelete() {
    if (!themeId) return
    if (!confirm('이 테마를 삭제할까요? 되돌릴 수 없습니다.')) return
    await deleteDoc(doc(db, 'themes', themeId))
    await deleteStorageFileIfUnused(theme.mainImage)
    navigate('/themes')
  }

  async function refreshVoices() {
    if (!themeId) return
    const snap = await getDocs(query(collection(db, 'voices'), where('themeId', '==', themeId)))
    setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
  }

  async function handleAddVoice() {
    if (!themeId || !newVoiceName.trim()) return
    // unlockMethod를 함께 박는다. Storage 규칙이 테마 문서를 다시 짚지 않고
    // 판정할 수 있어야 조회 한도(2회) 안에 든다 — storage.rules 주석 참고.
    await addDoc(collection(db, 'voices'), {
      themeId,
      unlockMethod: theme.unlockMethod,
      name: newVoiceName.trim(),
      audioUrl: '',
    })
    setNewVoiceName('')
    await refreshVoices()
  }

  async function handleVoiceAudioUploaded(voiceId: string, url: string) {
    const previousUrl = voices.find((v) => v.id === voiceId)?.audioUrl
    await setDoc(doc(db, 'voices', voiceId), { audioUrl: url }, { merge: true })
    await deleteStorageFileIfUnused(previousUrl, url)
    setVoices((prev) => prev.map((v) => (v.id === voiceId ? { ...v, audioUrl: url } : v)))
    showToast('오디오를 올렸습니다')
  }

  async function handleDeleteVoice(voiceId: string) {
    if (!confirm('이 목소리를 삭제할까요?')) return
    const audioUrl = voices.find((v) => v.id === voiceId)?.audioUrl
    await deleteDoc(doc(db, 'voices', voiceId))
    await deleteStorageFileIfUnused(audioUrl)
    setVoices((prev) => prev.filter((v) => v.id !== voiceId))
  }

  async function refreshVideos() {
    if (!themeId) return
    const snap = await getDocs(query(collection(db, 'videos'), where('themeId', '==', themeId)))
    setVideos(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VideoDoc)))
  }

  async function handleAddVideo() {
    if (!themeId || !newVideoName.trim()) return
    await addDoc(collection(db, 'videos'), {
      themeId,
      unlockMethod: theme.unlockMethod,
      name: newVideoName.trim(),
      videoUrl: '',
      durationSec: 0,
      focusX: 0.5,
      focusY: 0.5,
    })
    setNewVideoName('')
    await refreshVideos()
  }

  async function handleVideoUploaded(videoId: string, url: string, durationSec: number) {
    const previousUrl = videos.find((v) => v.id === videoId)?.videoUrl
    await setDoc(doc(db, 'videos', videoId), { videoUrl: url, durationSec }, { merge: true })
    await deleteStorageFileIfUnused(previousUrl, url)
    setVideos((prev) =>
      prev.map((v) => (v.id === videoId ? { ...v, videoUrl: url, durationSec } : v)),
    )
    showToast('영상을 올렸습니다')
  }

  /**
   * 초점을 문서에 쓴다.
   *
   * 앱은 영상을 받을 때 이 값을 기기에 복사해 두고, 알람이 울릴 때 거기서
   * 읽는다. 이미 받아 둔 기기에는 앱이 목록을 볼 때 반영된다.
   */
  async function handleSaveFocus(videoId: string, focus: { x: number; y: number }) {
    await setDoc(doc(db, 'videos', videoId), { focusX: focus.x, focusY: focus.y }, { merge: true })
    setVideos((prev) =>
      prev.map((v) => (v.id === videoId ? { ...v, focusX: focus.x, focusY: focus.y } : v)),
    )
    setFocusEditing(null)
    showToast('초점을 저장했습니다')
  }

  async function handleDeleteVideo(videoId: string) {
    if (!confirm('이 영상을 삭제할까요?')) return
    const videoUrl = videos.find((v) => v.id === videoId)?.videoUrl
    await deleteDoc(doc(db, 'videos', videoId))
    await deleteStorageFileIfUnused(videoUrl)
    setVideos((prev) => prev.filter((v) => v.id !== videoId))
  }

  async function handleIssueCode() {
    if (!themeId || !newCode.trim()) return
    // 서버 함수가 입력을 대문자로 다듬어 대조하므로 저장도 대문자로 맞춘다.
    const code = newCode.trim().toUpperCase()
    await setDoc(doc(db, 'codes', code), { active: true, themeId })
    setCodes((prev) => [...prev, { id: code, themeId, active: true }])
    setNewCode('')
    showToast(`코드 ${code} 발급 완료`)
  }

  async function handleToggleCode(code: CodeDoc) {
    const next = !code.active
    await setDoc(doc(db, 'codes', code.id), { active: next }, { merge: true })
    setCodes((prev) => prev.map((c) => (c.id === code.id ? { ...c, active: next } : c)))
    showToast(next ? `코드 ${code.id} 활성화` : `코드 ${code.id} 비활성화`)
  }

  async function handleCopyCode(code: string) {
    await navigator.clipboard.writeText(code)
    showToast(`${code} 복사했습니다`)
  }

  return (
    <div>
      <Link to="/themes" className="back-link">
        ← 테마 목록
      </Link>
      <div className="page-header">
        <div>
          <p className="eyebrow">{isNew ? '새 테마' : '테마 편집'}</p>
          <h1>{isNew ? '이름 없는 테마' : theme.name || '(이름 없음)'}</h1>
        </div>
        <div className="page-header-actions">
          {!isNew && (
            <button className="btn btn--danger" onClick={handleDelete}>
              삭제
            </button>
          )}
          <button className="btn btn--primary" onClick={handleSave} disabled={saving}>
            {saving ? '저장 중' : isNew ? '만들기' : '저장'}
          </button>
        </div>
      </div>

      <div className="editor-layout">
        <div>
          <div className="panel">
            <p className="panel-title">기본</p>
            <div className="field-grid">
              <label className="field span-2">
                <span>이름</span>
                <input
                  value={theme.name}
                  placeholder="앱에서 보일 테마 이름"
                  onChange={(e) => setTheme({ ...theme, name: e.target.value })}
                />
              </label>
              <label className="field">
                <span>종류</span>
                <select
                  value={theme.kind}
                  onChange={(e) => {
                    const nextKind = e.target.value === 'voicePack' ? 'voicePack' : 'skin'
                    if (
                      nextKind === 'voicePack' &&
                      !confirm(
                        '보이스팩은 앱 외형에 적용할 수 없습니다.\n' +
                          '이 테마를 적용 중이던 유저는 기본 테마로 돌아갑니다. 계속할까요?',
                      )
                    ) {
                      return
                    }
                    setTheme({ ...theme, kind: nextKind })
                  }}
                >
                  <option value="skin">스킨 테마</option>
                  <option value="voicePack">보이스팩</option>
                </select>
              </label>
              <label className="field">
                <span>개방 방식</span>
                <select
                  value={theme.unlockMethod}
                  onChange={(e) =>
                    setTheme({ ...theme, unlockMethod: e.target.value === 'code' ? 'code' : 'free' })
                  }
                >
                  <option value="free">무료</option>
                  <option value="code">코드 전용 (목록에서 숨김)</option>
                </select>
              </label>
              {!isVoicePack && (
                <>
                  <label className="field">
                    <span>정렬 순서</span>
                    <input
                      type="number"
                      value={theme.order}
                      onChange={(e) => setTheme({ ...theme, order: Number(e.target.value) })}
                    />
                  </label>
                  <label className="field">
                    <span>폰트</span>
                    <select
                      value={theme.fontType}
                      onChange={(e) =>
                        setTheme({ ...theme, fontType: e.target.value as 'GOTHIC' | 'DEFAULT' })
                      }
                    >
                      <option value="DEFAULT">Pretendard</option>
                      <option value="GOTHIC">고딕</option>
                    </select>
                  </label>
                </>
              )}
              <label className="field">
                <span>{isVoicePack ? '표지 이미지 (선택)' : '메인 이미지'}</span>
                <ImageUploader
                  storagePath={`themes/${storageThemeId}/main`}
                  currentUrl={theme.mainImage}
                  onUploaded={(url) => setTheme({ ...theme, mainImage: url })}
                />
              </label>
              {!isVoicePack && (
                <label className="field-check span-2">
                  <input
                    type="checkbox"
                    checked={theme.isDefault}
                    onChange={(e) => setTheme({ ...theme, isDefault: e.target.checked })}
                  />
                  기본 테마로 설정
                </label>
              )}
              {isVoicePack && (
                <p className="hint span-2">
                  보이스팩은 목소리 묶음입니다. 표지를 올리지 않으면 갤러리에서 강조색으로 그린
                  카드가 대신 보입니다. 앱 외형은 바뀌지 않습니다.
                </p>
              )}
            </div>
          </div>

          <div className="panel">
            <p className="panel-title">강조 컬러</p>
            <div className="swatch-grid">
              <ColorPickerField
                label="primaryLight (라이트 모드)"
                value={theme.primaryLight}
                onChange={(hex) => setTheme({ ...theme, primaryLight: hex })}
              />
              <ColorPickerField
                label="primaryDark (다크 모드)"
                value={theme.primaryDark}
                onChange={(hex) => setTheme({ ...theme, primaryDark: hex })}
              />
            </div>
            <p className="hint">
              바탕과 글자색은 모든 테마가 공유합니다. 테마가 정하는 색은 이 둘뿐입니다.
              어두운 바탕에서는 진한 색이 묻히니 다크 모드용은 조금 밝게 고르세요.
            </p>
          </div>
        </div>

        <div className="editor-aside">
          <p className="panel-title">미리보기</p>
          <ThemePreview theme={theme} />
        </div>
      </div>

      {!isNew && (
        <>
          <section style={{ marginTop: 36 }}>
            <div className="section-head">
              <h2>목소리</h2>
              <span className="mono">{voices.length}</span>
            </div>
            {voices.length === 0 ? (
              <div className="empty">
                <strong>등록된 목소리가 없습니다</strong>
                <span>이름을 먼저 만들고, 녹음 파일을 올리면 알람에서 쓸 수 있습니다.</span>
              </div>
            ) : (
              <div className="log">
                {voices.map((voice) => (
                  <div key={voice.id} className="voice-row">
                    <span className="voice-name">{voice.name}</span>
                    <StorageMedia url={voice.audioUrl} kind="audio" />
                    <ImageUploader
                      storagePath={`voices/${voice.id}/audio`}
                      currentUrl={voice.audioUrl}
                      onUploaded={(url) => handleVoiceAudioUploaded(voice.id, url)}
                      accept="audio/*"
                      label="오디오 올리기"
                    />
                    <button className="btn btn--danger btn--sm" onClick={() => handleDeleteVoice(voice.id)}>
                      삭제
                    </button>
                  </div>
                ))}
              </div>
            )}
            <div className="inline-form" style={{ marginTop: 12 }}>
              <input
                className="input"
                placeholder="새 목소리 이름"
                value={newVoiceName}
                onChange={(e) => setNewVoiceName(e.target.value)}
              />
              <button className="btn" onClick={handleAddVoice} disabled={!newVoiceName.trim()}>
                목소리 추가
              </button>
            </div>
          </section>

          {/* 보이스팩은 목소리 묶음이다. 영상은 스킨 테마에만 붙인다. */}
          <section style={{ marginTop: 36, display: isVoicePack ? 'none' : undefined }}>
            <div className="section-head">
              <h2>알람 영상</h2>
              <span className="mono">{videos.length}</span>
            </div>
            {videos.length === 0 ? (
              <div className="empty">
                <strong>등록된 영상이 없습니다</strong>
                <span>알람이 울릴 때 전체화면으로 재생됩니다. 최대 30초 · 20MB.</span>
              </div>
            ) : (
              <div className="log">
                {videos.map((video) => (
                  <div key={video.id} className="voice-row">
                    <span className="voice-name">{video.name}</span>
                    {video.videoUrl && (
                      <>
                        <StorageMedia url={video.videoUrl} kind="video" />
                        <span className="mono">{video.durationSec}초</span>
                      </>
                    )}
                    <button
                      className="btn btn--sm"
                      onClick={() => setFocusEditing(video)}
                      disabled={!video.videoUrl}
                    >
                      편집
                    </button>
                    <VideoUploader
                      storagePath={`videos/${video.id}/source`}
                      currentUrl={video.videoUrl}
                      onUploaded={(url, dur) => handleVideoUploaded(video.id, url, dur)}
                    />
                    <button className="btn btn--danger btn--sm" onClick={() => handleDeleteVideo(video.id)}>
                      삭제
                    </button>
                  </div>
                ))}
              </div>
            )}
            {focusEditing && (
              <VideoFocusModal
                videoUrl={focusEditing.videoUrl}
                focus={{ x: focusEditing.focusX ?? 0.5, y: focusEditing.focusY ?? 0.5 }}
                onSave={(focus) => handleSaveFocus(focusEditing.id, focus)}
                onCancel={() => setFocusEditing(null)}
              />
            )}
            <div className="inline-form" style={{ marginTop: 12 }}>
              <input
                className="input"
                placeholder="새 영상 이름"
                value={newVideoName}
                onChange={(e) => setNewVideoName(e.target.value)}
              />
              <button className="btn" onClick={handleAddVideo} disabled={!newVideoName.trim()}>
                영상 추가
              </button>
            </div>
          </section>

          {theme.unlockMethod === 'code' && (
            <section style={{ marginTop: 36 }}>
              <div className="section-head">
                <h2>개방 코드</h2>
                <span className="mono">{codes.length}</span>
              </div>
              {codes.length === 0 ? (
                <div className="empty">
                  <strong>발급된 코드가 없습니다</strong>
                  <span>코드가 없으면 이 테마는 아무도 열 수 없습니다.</span>
                </div>
              ) : (
                <div className="log">
                  {codes.map((code) => (
                    <div key={code.id} className="voice-row">
                      <span className="mono">{code.id}</span>
                      <span className={code.active ? 'badge' : 'badge badge--muted'}>
                        {code.active ? '활성' : '비활성'}
                      </span>
                      <button className="btn btn--sm" onClick={() => handleCopyCode(code.id)}>
                        복사
                      </button>
                      <button className="btn btn--sm" onClick={() => handleToggleCode(code)}>
                        {code.active ? '비활성화' : '활성화'}
                      </button>
                    </div>
                  ))}
                </div>
              )}
              <div className="inline-form" style={{ marginTop: 12 }}>
                <input
                  className="input mono"
                  placeholder="코드 (비우고 '무작위 생성'을 권장)"
                  value={newCode}
                  onChange={(e) => setNewCode(e.target.value.toUpperCase())}
                />
                <button className="btn" onClick={() => setNewCode(generateCode())}>
                  무작위 생성
                </button>
                <button className="btn btn--primary" onClick={handleIssueCode} disabled={!newCode.trim()}>
                  코드 발급
                </button>
              </div>
              <p className="hint">
                유출된 코드는 비활성화하면 즉시 막힙니다. 이미 개방한 유저의 목소리는 그대로
                남습니다. 서버가 코드 대입을 시간당 20회로 제한하지만, 짧은 코드는 여전히 위험하니
                무작위 생성을 쓰세요.
              </p>
            </section>
          )}
        </>
      )}
      {toast}
    </div>
  )
}
