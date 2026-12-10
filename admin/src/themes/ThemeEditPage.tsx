import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { collection, deleteDoc, doc, getDoc, setDoc } from 'firebase/firestore'
import { getBlob, ref, uploadBytes } from 'firebase/storage'
import { db, storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { makePreviewCover } from '../imageResize'
import { defaultLockConflict, normalizeMinSubMonth, shouldRegenerateCover, uploadLockMetadata } from '../subscriberLock'
import { applyLockToUrls } from '../subscriberLockApply'
import { buildStorageUrl } from '../storageUrl'
import { deleteStorageFileIfUnused } from '../storageCleanup'
import { ImageUploader } from '../components/ImageUploader'
import { ColorPickerField } from '../components/ColorPickerField'
import { useToast } from '../components/Toast'
import { ThemePreview } from './ThemePreview'
import { EMPTY_THEME, normalizeTheme, THEME_FONT_OPTIONS, type ThemeDoc, type ThemeFontKey } from './types'

/** 글꼴 파일로 받는 확장자. 앱(안드로이드)이 읽을 수 있는 것만 둔다. */
const FONT_ACCEPT = '.ttf,.otf,font/ttf,font/otf'

/**
 * 테마 편집. 테마는 앱 외형(이미지·색·글꼴)만 정한다.
 * 목소리와 알람 영상은 보이스팩 화면(/voice-packs)에서 다룬다.
 */
export function ThemeEditPage() {
  const { themeId } = useParams()
  const isNew = !themeId
  const navigate = useNavigate()
  const { toast, showToast } = useToast()
  const [theme, setTheme] = useState<Omit<ThemeDoc, 'id'>>(EMPTY_THEME)
  const [saving, setSaving] = useState(false)
  /** 입력칸 문자열. 저장할 때 normalizeMinSubMonth로 검증한다. */
  const [minText, setMinText] = useState('')
  /** 문서에 기록돼 있는 값. 새로 올리는 파일은 이 값으로 찍어 문서와 맞춘다. */
  const [savedMin, setSavedMin] = useState<number | null>(null)
  /** 메타데이터 갱신에 실패한 파일 수. 0보다 크면 "다시 적용"을 보여 준다. */
  const [stampFailed, setStampFailed] = useState(0)
  /** 업로드 뒤 후처리(재잠금·표지 생성)가 도는 개수. */
  const [working, setWorking] = useState(0)
  /** 업로드 중인 업로더 키. */
  const [uploading, setUploading] = useState<Set<string>>(new Set())
  /** 표지를 만들지 못한 사유. 성공하거나 직접 올리면 지운다. */
  const [coverFailed, setCoverFailed] = useState<string | null>(null)
  /** 저장된 최신 값. 저장 뒤에 끝나는 업로드가 옛 값으로 찍히지 않게 ref로도 쥔다. */
  const savedMinRef = useRef<number | null>(null)
  /** 저장 전까지 지우지 않을 교체 전 파일. 문서를 쓴 뒤에 정리한다. */
  const staleMain = useRef<string[]>([])
  const staleCover = useRef<string[]>([])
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
      if (!snap.exists()) return
      setTheme(normalizeTheme(snap.data()))
      const m = snap.data().minSubMonth
      const loaded = typeof m === 'number' && m > 0 ? m : null
      updateSavedMin(loaded)
      setMinText(loaded ? String(loaded) : '')
    })
  }, [themeId])

  /** 입력칸의 현재 값. 잘못된 값이면 null(공개)로 본다 — 저장 때는 따로 검증한다. */
  function formMin(): number | null {
    try {
      return normalizeMinSubMonth(minText)
    } catch {
      return null
    }
  }

  /**
   * 메인 이미지를 흐리게 줄여 `themes/{id}/cover.webp`로 올리고 URL을 돌려준다.
   * 메타데이터를 찍지 않아 잠기지 않는다. 실패하면 던진다.
   */
  async function generateCover(mainUrl: string): Promise<string> {
    // 자동 생성 표지는 coverAuto로 표시한다(호출한 쪽이 문서에 반영).
    const blob = await makePreviewCover(await getBlob(ref(storage, mainUrl)))
    const fileRef = ref(storage, `themes/${storageThemeId}/cover.webp`)
    await uploadBytes(fileRef, blob, { cacheControl: STORAGE_CACHE_CONTROL, contentType: 'image/webp' })
    return buildStorageUrl(fileRef)
  }

  /** 새 표지 URL을 반영한다. 옛 표지 파일은 저장한 뒤에 치운다(문서가 아직 옛 URL을 가리킨다). */
  function applyCover(url: string, auto: boolean) {
    if (theme.coverImage) staleCover.current.push(theme.coverImage)
    setCoverFailed(null)
    setTheme((prev) => ({ ...prev, coverImage: url, coverAuto: auto }))
  }

  async function handleMainUploaded(url: string) {
    if (theme.mainImage) staleMain.current.push(theme.mainImage)
    setTheme((prev) => ({ ...prev, mainImage: url }))
    setWorking((n) => n + 1)
    try {
      // 업로드가 끝나는 사이 저장이 끝났을 수 있다. 저장된 최신 값으로 다시 찍는다.
      const failed = await applyLockToUrls([url], savedMinRef.current)
      if (failed > 0) setStampFailed((n) => n + failed)
      // 잠긴 스킨이면 새 본 이미지에 맞춰 공개 미리보기를 다시 만든다(직접 올린 표지는 덮지 않는다).
      if (shouldRegenerateCover({ locked: !!formMin(), coverImage: theme.coverImage, coverAuto: theme.coverAuto })) {
        try {
          applyCover(await generateCover(url), true)
        } catch (e) {
          setCoverFailed(e instanceof Error ? e.message : String(e))
        }
      }
    } finally {
      setWorking((n) => n - 1)
    }
  }

  /** 기본 테마인데 잠금을 걸려는 중이면 그 안내. 저장을 막는다. */
  const lockConflict = defaultLockConflict(theme.isDefault, formMin())

  async function handleRestamp() {
    const failed = await applyLockToUrls([theme.mainImage], savedMinRef.current)
    setStampFailed(failed)
    showToast(failed ? `파일 ${failed}개에 잠금을 적용하지 못했습니다` : '잠금을 모두 적용했습니다')
  }

  async function handleSave() {
    if (theme.font === 'custom' && !theme.fontUrl) {
      showToast('글꼴 파일을 올리거나 다른 글꼴을 고르세요')
      return
    }
    let min: number | null
    try {
      min = normalizeMinSubMonth(minText)
    } catch (e) {
      showToast(e instanceof Error ? e.message : '구독 개월수를 확인해 주세요')
      return
    }
    const conflict = defaultLockConflict(theme.isDefault, min)
    if (conflict) {
      showToast(conflict)
      return
    }
    setSaving(true)
    try {
      // merge 없이 통째로 쓴다. 옛 문서에 남은 kind·fontType 같은 필드를
      // normalizeTheme이 떨궜으므로, 덮어써야 문서에서도 사라진다.
      const id = themeId ?? draftId
      // minSubMonth는 입력칸 값으로 다시 정한다. 공개면 필드를 아예 뺀다.
      // eslint-disable-next-line @typescript-eslint/no-unused-vars
      const { minSubMonth: _old, ...rest } = theme
      const next: Omit<ThemeDoc, 'id'> = min ? { ...rest, minSubMonth: min } : rest
      // 잠기는데 표지가 없으면 만든다. 공개로 풀 때는 표지를 그대로 둔다(앱이 mainImage로 폴백).
      let coverError: string | null = null
      if (next.mainImage && shouldRegenerateCover({ locked: !!min, coverImage: next.coverImage, coverAuto: next.coverAuto })) {
        try {
          if (next.coverImage) staleCover.current.push(next.coverImage)
          next.coverImage = await generateCover(next.mainImage)
          next.coverAuto = true
        } catch (e) {
          coverError = e instanceof Error ? e.message : String(e)
        }
      }
      setCoverFailed(coverError)
      // 문서를 먼저 쓰고 파일을 찍는다. 중간에 끊겨도 문서가 더 엄격한 쪽이다.
      await setDoc(doc(db, 'themes', id), next)
      setTheme(next)
      updateSavedMin(min)
      // 문서를 쓴 뒤라 교체 전 파일을 치워도 된다. 표지는 늘, 본 이미지는 잠긴 때만.
      for (const prev of staleCover.current) await deleteStorageFileIfUnused(prev, next.coverImage)
      staleCover.current = []
      if (min) for (const prev of staleMain.current) await deleteStorageFileIfUnused(prev, next.mainImage)
      staleMain.current = []
      const failed = await applyLockToUrls([next.mainImage], min)
      setStampFailed(failed)
      if (failed > 0) {
        showToast(`저장했지만 파일 ${failed}개에 잠금을 적용하지 못했습니다. 다시 적용하세요`)
      } else if (coverError) {
        showToast('저장했지만 미리보기 표지를 만들지 못했습니다')
      } else if (isNew) {
        navigate(`/themes/${id}`)
      } else {
        showToast('테마를 저장했습니다')
      }
    } catch (e) {
      showToast(`저장하지 못했습니다: ${e instanceof Error ? e.message : String(e)}`)
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete() {
    if (!themeId) return
    if (!confirm('이 테마를 삭제할까요? 되돌릴 수 없습니다.')) return
    await deleteDoc(doc(db, 'themes', themeId))
    await deleteStorageFileIfUnused(theme.mainImage)
    await deleteStorageFileIfUnused(theme.coverImage)
    await deleteStorageFileIfUnused(theme.fontUrl)
    await deleteStorageFileIfUnused(theme.fontBoldUrl)
    navigate('/themes')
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
          <button className="btn btn--primary" onClick={handleSave} disabled={saving || busy || !!lockConflict}>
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
                <span>공개 상태</span>
                <select
                  value={theme.draft ? 'draft' : 'published'}
                  onChange={(e) => setTheme({ ...theme, draft: e.target.value === 'draft' })}
                >
                  <option value="published">공개</option>
                  <option value="draft">작업 중 (앱 갤러리에서 숨김)</option>
                </select>
              </label>
              <label className="field">
                <span>정렬 순서</span>
                <input
                  type="number"
                  value={theme.order}
                  onChange={(e) => setTheme({ ...theme, order: Number(e.target.value) })}
                />
              </label>
              <label className="field">
                <span>메인 이미지</span>
                <ImageUploader
                  storagePath={`themes/${storageThemeId}/main`}
                  currentUrl={theme.mainImage}
                  onUploaded={handleMainUploaded}
                  onBusyChange={trackBusy('main')}
                  disabled={saving}
                  customMetadata={uploadLockMetadata(savedMin)}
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
              {minText.trim() !== '' && minText.trim() !== '0' && (
                <div className="field span-2">
                  <span>미리보기 표지 (잠기지 않고 흐리게 보입니다)</span>
                  <ImageUploader
                    storagePath={`themes/${storageThemeId}/cover`}
                    currentUrl={theme.coverImage}
                    onUploaded={(url) => applyCover(url, false)}
                    onBusyChange={trackBusy('cover')}
                    disabled={saving}
                    label="표지 직접 올리기"
                  />
                  {working > 0 && <span className="hint-text">처리 중</span>}
                  {coverFailed && (
                    <span className="error-text">
                      미리보기 표지를 만들지 못했습니다: {coverFailed}. 표지를 직접 올리거나 다시 저장하세요
                    </span>
                  )}
                </div>
              )}
              {stampFailed > 0 && (
                <div className="field span-2">
                  <span className="error-text">파일 {stampFailed}개에 잠금을 적용하지 못했습니다</span>
                  <button className="btn btn--sm" onClick={handleRestamp}>
                    다시 적용
                  </button>
                </div>
              )}
              <label className="field-check span-2">
                <input
                  type="checkbox"
                  checked={theme.isDefault}
                  onChange={(e) => setTheme({ ...theme, isDefault: e.target.checked })}
                />
                기본 테마로 설정
              </label>
              {lockConflict && <span className="error-text span-2">{lockConflict}</span>}
            </div>
          </div>

          <div className="panel">
            <p className="panel-title">글꼴</p>
            <div className="field-grid">
              <label className="field span-2">
                <span>앱 전체에 쓸 글꼴</span>
                <select
                  value={theme.font}
                  onChange={(e) => setTheme({ ...theme, font: e.target.value as ThemeFontKey })}
                >
                  {THEME_FONT_OPTIONS.map((o) => (
                    <option key={o.value} value={o.value}>
                      {o.label}
                    </option>
                  ))}
                </select>
              </label>
              {theme.font === 'custom' && (
                <>
                  <label className="field">
                    <span>보통 굵기 (필수)</span>
                    <ImageUploader
                      storagePath={`themes/${storageThemeId}/font-regular`}
                      currentUrl={theme.fontUrl}
                      onUploaded={(url) => setTheme({ ...theme, fontUrl: url })}
                      accept={FONT_ACCEPT}
                      label="글꼴 올리기"
                      disabled={saving}
                    />
                  </label>
                  <label className="field">
                    <span>굵게 (선택)</span>
                    <ImageUploader
                      storagePath={`themes/${storageThemeId}/font-bold`}
                      currentUrl={theme.fontBoldUrl}
                      onUploaded={(url) => setTheme({ ...theme, fontBoldUrl: url })}
                      accept={FONT_ACCEPT}
                      label="글꼴 올리기"
                      disabled={saving}
                    />
                  </label>
                </>
              )}
            </div>
            {theme.font === 'custom' ? (
              <p className="hint">
                ttf·otf 파일을 올리세요. 앱은 테마를 적용할 때 한 번 받아 두고, 받는 동안은 기본
                글꼴로 보입니다. 한글 글꼴은 한 벌에 수 MB라 받는 데 시간이 걸릴 수 있습니다. 앱에
                넣어 배포해도 되는 라이선스인지 먼저 확인하세요.
              </p>
            ) : (
              <p className="hint">앱에 들어 있는 글꼴이라 적용하는 즉시 바뀝니다.</p>
            )}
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
      {toast}
    </div>
  )
}
