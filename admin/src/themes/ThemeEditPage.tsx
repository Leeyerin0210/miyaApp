import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { collection, deleteDoc, doc, getDoc, setDoc } from 'firebase/firestore'
import { db } from '../firebase'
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
      if (snap.exists()) setTheme(normalizeTheme(snap.data()))
    })
  }, [themeId])

  async function handleSave() {
    if (theme.font === 'custom' && !theme.fontUrl) {
      showToast('글꼴 파일을 올리거나 다른 글꼴을 고르세요')
      return
    }
    setSaving(true)
    try {
      // merge 없이 통째로 쓴다. 옛 문서에 남은 kind·fontType 같은 필드를
      // normalizeTheme이 떨궜으므로, 덮어써야 문서에서도 사라진다.
      const id = themeId ?? draftId
      await setDoc(doc(db, 'themes', id), theme)
      if (isNew) {
        navigate(`/themes/${id}`)
      } else {
        showToast('테마를 저장했습니다')
      }
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete() {
    if (!themeId) return
    if (!confirm('이 테마를 삭제할까요? 되돌릴 수 없습니다.')) return
    await deleteDoc(doc(db, 'themes', themeId))
    await deleteStorageFileIfUnused(theme.mainImage)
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
                  onUploaded={(url) => setTheme({ ...theme, mainImage: url })}
                />
              </label>
              <label className="field-check span-2">
                <input
                  type="checkbox"
                  checked={theme.isDefault}
                  onChange={(e) => setTheme({ ...theme, isDefault: e.target.checked })}
                />
                기본 테마로 설정
              </label>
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
