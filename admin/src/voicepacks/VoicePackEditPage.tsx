import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  addDoc,
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  where,
} from 'firebase/firestore'
import { db } from '../firebase'
import { normalizeMinSubMonth, uploadLockMetadata } from '../subscriberLock'
import { applyLockToUrls, listPackFileUrls } from '../subscriberLockApply'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { ImageUploader } from '../components/ImageUploader'
import { VideoUploader } from '../components/VideoUploader'
import { VideoFocusModal } from '../components/VideoFocusModal'
import { StorageMedia } from '../components/StorageMedia'
import { useToast } from '../components/Toast'
import type { ThemeDoc } from '../themes/types'
import { isLegacyVoicePackDoc, liveThemeIds } from './themeLinks'
import { EMPTY_VOICE_PACK, type VideoDoc, type VoiceDoc, type VoicePackDoc } from './types'

/**
 * 보이스팩 편집. 이름·공개 상태·순서와, 팩에 묶인 목소리·알람 영상을 다룬다.
 */
export function VoicePackEditPage() {
  const { packId } = useParams()
  const isNew = !packId
  const navigate = useNavigate()
  const { toast, showToast } = useToast()
  const [pack, setPack] = useState<Omit<VoicePackDoc, 'id'>>(EMPTY_VOICE_PACK)
  const [voices, setVoices] = useState<VoiceDoc[]>([])
  const [videos, setVideos] = useState<VideoDoc[]>([])
  const [focusEditing, setFocusEditing] = useState<VideoDoc | null>(null)
  const [newVideoName, setNewVideoName] = useState('')
  const [newVoiceName, setNewVoiceName] = useState('')
  const [saving, setSaving] = useState(false)
  const [themes, setThemes] = useState<ThemeDoc[]>([])
  const [themesLoaded, setThemesLoaded] = useState(false)
  /** 문서에 있던 그대로의 값. 체크 상태는 여기서 지금 있는 테마만 걸러 쓴다. */
  const [rawThemeIds, setRawThemeIds] = useState<string[]>([])
  const themeIds = liveThemeIds(rawThemeIds, themes)
  const noTheme = themesLoaded && themeIds.length === 0
  /** 입력칸 문자열. 저장할 때 normalizeMinSubMonth로 검증한다. */
  const [minText, setMinText] = useState('')
  /** 문서에 기록돼 있는 값. 새로 올리는 파일은 이 값으로 찍어 문서와 맞춘다. */
  const [savedMin, setSavedMin] = useState<number | null>(null)
  /** 메타데이터 갱신에 실패한 파일 수. 0보다 크면 "다시 적용"을 보여 준다. */
  const [stampFailed, setStampFailed] = useState(0)
  /** 저장된 최신 값. 저장 뒤에 끝나는 업로드가 옛 값으로 찍히지 않게 ref로도 쥔다. */
  const savedMinRef = useRef<number | null>(null)
  const [working, setWorking] = useState(0)
  const [uploading, setUploading] = useState<Set<string>>(new Set())
  const busy = working > 0 || uploading.size > 0

  function trackBusy(key: string) {
    return (b: boolean) =>
      setUploading((prev) => {
        const next = new Set(prev)
        if (b) next.add(key)
        else next.delete(key)
        return next
      })
  }
  function updateSavedMin(v: number | null) {
    savedMinRef.current = v
    setSavedMin(v)
  }

  /** 방금 올린 파일에 저장된 최신 잠금 값을 다시 찍는다. 실패는 다시 적용 표시에 더한다. */
  async function restampUploaded(url: string) {
    const failed = await applyLockToUrls([url], savedMinRef.current)
    if (failed > 0) setStampFailed((n) => (n < 0 ? n : n + failed))
  }

  useEffect(() => {
    // orderBy('order')는 order 없는 문서를 빼 버려 저장 때 그 연결이 지워지므로 전부 받아 직접 정렬한다.
    getDocs(collection(db, 'themes'))
      .then((snap) => {
        const list = snap.docs
          .map((d) => ({ id: d.id, ...d.data() } as ThemeDoc & { kind?: string }))
          .filter((t) => !isLegacyVoicePackDoc(t))
          .sort((a, b) => (a.order ?? Number.MAX_SAFE_INTEGER) - (b.order ?? Number.MAX_SAFE_INTEGER))
        setThemes(list)
        setThemesLoaded(true)
      })
      .catch(() => showToast('테마 목록을 불러오지 못했습니다'))
  }, [])

  useEffect(() => {
    if (!packId) return
    getDoc(doc(db, 'voicePacks', packId)).then((snap) => {
      if (!snap.exists()) return
      setPack({ ...EMPTY_VOICE_PACK, ...(snap.data() as Partial<VoicePackDoc>) })
      const t = snap.data().themeIds
      setRawThemeIds(Array.isArray(t) ? (t as string[]) : [])
      const m = snap.data().minSubMonth
      const loaded = typeof m === 'number' && m > 0 ? m : null
      updateSavedMin(loaded)
      setMinText(loaded ? String(loaded) : '')
    })
    refreshVoices()
    refreshVideos()
    // refresh 함수는 packId만 본다. 의존성에 넣으면 매 렌더마다 다시 읽는다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [packId])

  /** 팩 소속 파일 전부에 문서의 잠금 값을 다시 찍는다(멱등). 실패한 개수를 돌려준다. */
  async function restampFiles(min: number | null): Promise<number> {
    const failed = await applyLockToUrls(await listPackFileUrls(packId!), min)
    setStampFailed(failed)
    return failed
  }

  async function handleRestamp() {
    try {
      const failed = await restampFiles(savedMinRef.current)
      showToast(failed ? `파일 ${failed}개에 잠금을 적용하지 못했습니다` : '잠금을 모두 적용했습니다')
    } catch {
      showToast('파일 목록을 읽지 못했습니다')
    }
  }

  function toggleTheme(id: string, on: boolean) {
    setRawThemeIds(on ? [...themeIds, id] : themeIds.filter((t) => t !== id))
  }

  async function handleSave() {
    if (noTheme) {
      showToast('테마를 하나 이상 골라야 저장할 수 있습니다')
      return
    }
    let min: number | null
    try {
      min = normalizeMinSubMonth(minText)
    } catch (e) {
      showToast(e instanceof Error ? e.message : '구독 개월수를 확인해 주세요')
      return
    }
    setSaving(true)
    try {
      // eslint-disable-next-line @typescript-eslint/no-unused-vars
      const { minSubMonth: _old, themeIds: _oldThemes, ...base } = pack
      const rest = { ...base, themeIds }
      if (isNew) {
        const created = await addDoc(collection(db, 'voicePacks'), min ? { ...rest, minSubMonth: min } : rest)
        navigate(`/voice-packs/${created.id}`)
      } else {
        // 문서를 먼저 쓰고 파일을 찍는다. 공개로 풀면 필드를 지운다.
        await setDoc(
          doc(db, 'voicePacks', packId!),
          { ...rest, minSubMonth: min ?? deleteField() },
          { merge: true },
        )
        updateSavedMin(min)
        let failed: number
        try {
          failed = await restampFiles(min)
        } catch {
          // 목록을 못 읽으면 어느 파일도 확인하지 못한 것이다. 다시 적용으로 재시도한다.
          failed = -1
          setStampFailed(-1)
        }
        showToast(
          failed === 0
            ? '보이스팩을 저장했습니다'
            : '저장했지만 일부 파일에 잠금을 적용하지 못했습니다. 다시 적용하세요',
        )
      }
    } catch (e) {
      showToast(`저장하지 못했습니다: ${e instanceof Error ? e.message : String(e)}`)
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete() {
    if (!packId) return
    if (voices.length > 0 || videos.length > 0) {
      alert('목소리와 영상을 먼저 모두 지워야 팩을 삭제할 수 있습니다.')
      return
    }
    if (!confirm('이 보이스팩을 삭제할까요? 되돌릴 수 없습니다.')) return
    await deleteDoc(doc(db, 'voicePacks', packId))
    navigate('/voice-packs')
  }

  async function refreshVoices() {
    if (!packId) return
    const snap = await getDocs(query(collection(db, 'voices'), where('packId', '==', packId)))
    setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
  }

  async function handleAddVoice() {
    if (!packId || !newVoiceName.trim()) return
    await addDoc(collection(db, 'voices'), {
      packId,
      name: newVoiceName.trim(),
      audioUrl: '',
    })
    setNewVoiceName('')
    await refreshVoices()
  }

  async function handleVoiceAudioUploaded(voiceId: string, url: string) {
    const previousUrl = voices.find((v) => v.id === voiceId)?.audioUrl
    setWorking((n) => n + 1)
    try {
      // 파일을 먼저 잠그고 URL을 문서에 올린다. 실패해도 문서는 쓰고 다시 적용에 맡긴다.
      await restampUploaded(url)
      await setDoc(doc(db, 'voices', voiceId), { audioUrl: url }, { merge: true })
      await deleteStorageFileIfUnused(previousUrl, url)
      setVoices((prev) => prev.map((v) => (v.id === voiceId ? { ...v, audioUrl: url } : v)))
      showToast('오디오를 올렸습니다')
    } finally {
      setWorking((n) => n - 1)
    }
  }

  async function handleDeleteVoice(voiceId: string) {
    if (!confirm('이 목소리를 삭제할까요?')) return
    const audioUrl = voices.find((v) => v.id === voiceId)?.audioUrl
    await deleteDoc(doc(db, 'voices', voiceId))
    await deleteStorageFileIfUnused(audioUrl)
    setVoices((prev) => prev.filter((v) => v.id !== voiceId))
  }

  async function refreshVideos() {
    if (!packId) return
    const snap = await getDocs(query(collection(db, 'videos'), where('packId', '==', packId)))
    setVideos(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VideoDoc)))
  }

  async function handleAddVideo() {
    if (!packId || !newVideoName.trim()) return
    await addDoc(collection(db, 'videos'), {
      packId,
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
    setWorking((n) => n + 1)
    try {
      await restampUploaded(url)
      await setDoc(doc(db, 'videos', videoId), { videoUrl: url, durationSec }, { merge: true })
      await deleteStorageFileIfUnused(previousUrl, url)
      setVideos((prev) =>
        prev.map((v) => (v.id === videoId ? { ...v, videoUrl: url, durationSec } : v)),
      )
      showToast('영상을 올렸습니다')
    } finally {
      setWorking((n) => n - 1)
    }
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

  return (
    <div>
      <Link to="/voice-packs" className="back-link">
        ← 보이스팩 목록
      </Link>
      <div className="page-header">
        <div>
          <p className="eyebrow">{isNew ? '새 보이스팩' : '보이스팩 편집'}</p>
          <h1>{isNew ? '이름 없는 보이스팩' : pack.name || '(이름 없음)'}</h1>
        </div>
        <div className="page-header-actions">
          {!isNew && (
            <button className="btn btn--danger" onClick={handleDelete}>
              삭제
            </button>
          )}
          <button className="btn btn--primary" onClick={handleSave} disabled={saving || busy || !themesLoaded || noTheme}>
            {saving ? '저장 중' : isNew ? '만들기' : '저장'}
          </button>
          {noTheme && <span className="error-text">테마를 하나 이상 골라야 저장할 수 있습니다</span>}
        </div>
      </div>

      <div className="panel">
        <p className="panel-title">기본</p>
        <div className="field-grid">
          <label className="field span-2">
            <span>이름</span>
            <input
              value={pack.name}
              placeholder="앱에서 보일 보이스팩 이름"
              onChange={(e) => setPack({ ...pack, name: e.target.value })}
            />
          </label>
          <label className="field">
            <span>공개 상태</span>
            <select
              value={pack.draft ? 'draft' : 'published'}
              onChange={(e) => setPack({ ...pack, draft: e.target.value === 'draft' })}
            >
              <option value="published">공개</option>
              <option value="draft">작업 중 (앱에서 숨김)</option>
            </select>
          </label>
          <label className="field">
            <span>정렬 순서</span>
            <input
              type="number"
              value={pack.order}
              onChange={(e) => setPack({ ...pack, order: Number(e.target.value) })}
            />
          </label>
          <label className="field">
            <span>구독 N개월부터</span>
            <input
              type="text"
              inputMode="numeric"
              value={minText}
              placeholder="비우면 모두에게 공개"
              onChange={(e) => setMinText(e.target.value)}
            />
            <span className="hint-text">비우면 모두에게 공개</span>
          </label>
          <div className="field span-2">
            <span>연결할 테마</span>
            {themesLoaded && themes.length === 0 && <span className="hint-text">테마가 없습니다</span>}
            {themes.map((t) => (
              <label key={t.id}>
                <input
                  type="checkbox"
                  checked={themeIds.includes(t.id)}
                  onChange={(e) => toggleTheme(t.id, e.target.checked)}
                />{' '}
                {t.name || '(이름 없음)'}
                {t.draft ? ' (작업 중)' : ''}
              </label>
            ))}
          </div>
        </div>
        {stampFailed !== 0 && (
          <p className="hint">
            <span className="error-text">
              {stampFailed > 0
                ? `파일 ${stampFailed}개에 잠금을 적용하지 못했습니다`
                : '파일 목록을 읽지 못해 잠금을 적용하지 못했습니다'}
            </span>{' '}
            <button className="btn btn--sm" onClick={handleRestamp}>
              다시 적용
            </button>
          </p>
        )}
        {isNew && <p className="hint">만든 뒤에 목소리와 영상을 추가할 수 있습니다.</p>}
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
                      customMetadata={uploadLockMetadata(savedMin)}
                      onBusyChange={trackBusy(`voice:${voice.id}`)}
                      disabled={saving}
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

          <section style={{ marginTop: 36 }}>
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
                      customMetadata={uploadLockMetadata(savedMin)}
                      onBusyChange={trackBusy(`video:${video.id}`)}
                      disabled={saving}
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
        </>
      )}
      {toast}
    </div>
  )
}
