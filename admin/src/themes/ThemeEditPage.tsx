import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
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
import { ImageUploader } from '../components/ImageUploader'
import { ColorPickerField } from '../components/ColorPickerField'
import { EMPTY_THEME, type ThemeDoc } from './types'

interface VoiceDoc {
  id: string
  themeId: string
  name: string
  audioUrl: string
}

export function ThemeEditPage() {
  const { themeId } = useParams()
  const isNew = !themeId
  const navigate = useNavigate()
  const [theme, setTheme] = useState<Omit<ThemeDoc, 'id'>>(EMPTY_THEME)
  const [voices, setVoices] = useState<VoiceDoc[]>([])
  const [newVoiceName, setNewVoiceName] = useState('')
  const [newCode, setNewCode] = useState('')

  useEffect(() => {
    if (!themeId) return
    getDoc(doc(db, 'themes', themeId)).then((snap) => {
      if (snap.exists()) setTheme(snap.data() as Omit<ThemeDoc, 'id'>)
    })
    const q = query(collection(db, 'voices'), where('themeId', '==', themeId))
    getDocs(q).then((snap) => {
      setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
    })
  }, [themeId])

  async function handleSave() {
    if (isNew) {
      const created = await addDoc(collection(db, 'themes'), theme)
      navigate(`/themes/${created.id}`)
    } else {
      await setDoc(doc(db, 'themes', themeId!), theme, { merge: true })
      navigate('/themes')
    }
  }

  async function handleDelete() {
    if (!themeId) return
    if (!confirm('이 테마를 삭제할까요?')) return
    await deleteDoc(doc(db, 'themes', themeId))
    navigate('/themes')
  }

  async function handleAddVoice() {
    if (!themeId || !newVoiceName.trim()) return
    await addDoc(collection(db, 'voices'), {
      themeId,
      name: newVoiceName.trim(),
      audioUrl: '',
    })
    setNewVoiceName('')
    const q = query(collection(db, 'voices'), where('themeId', '==', themeId))
    const snap = await getDocs(q)
    setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
  }

  async function handleVoiceAudioUploaded(voiceId: string, url: string) {
    await setDoc(doc(db, 'voices', voiceId), { audioUrl: url }, { merge: true })
    setVoices((prev) => prev.map((v) => (v.id === voiceId ? { ...v, audioUrl: url } : v)))
  }

  async function handleDeleteVoice(voiceId: string) {
    if (!confirm('이 목소리를 삭제할까요?')) return
    await deleteDoc(doc(db, 'voices', voiceId))
    setVoices((prev) => prev.filter((v) => v.id !== voiceId))
  }

  async function handleIssueCode() {
    if (!themeId || !newCode.trim()) return
    await setDoc(doc(db, 'codes', newCode.trim()), { active: true, themeId })
    setNewCode('')
    alert(`코드 "${newCode.trim()}" 발급 완료`)
  }

  return (
    <div>
      <h1>{isNew ? '새 테마' : theme.name || '테마 편집'}</h1>
      <div className="form-grid">
        <label>
          이름
          <input value={theme.name} onChange={(e) => setTheme({ ...theme, name: e.target.value })} />
        </label>
        <label>
          정렬 순서
          <input
            type="number"
            value={theme.order}
            onChange={(e) => setTheme({ ...theme, order: Number(e.target.value) })}
          />
        </label>
        <label>
          <input
            type="checkbox"
            checked={theme.isDefault}
            onChange={(e) => setTheme({ ...theme, isDefault: e.target.checked })}
          />
          기본 테마
        </label>
        <label>
          언락 방식
          <select
            value={theme.unlockMethod ?? 'free'}
            onChange={(e) =>
              setTheme({ ...theme, unlockMethod: e.target.value === 'code' ? 'code' : undefined })
            }
          >
            <option value="free">무료</option>
            <option value="code">코드 필요</option>
          </select>
        </label>
        <label>
          폰트
          <select
            value={theme.fontType}
            onChange={(e) => setTheme({ ...theme, fontType: e.target.value as 'GOTHIC' | 'DEFAULT' })}
          >
            <option value="DEFAULT">Pretendard</option>
            <option value="GOTHIC">고딕</option>
          </select>
        </label>
        <ColorPickerField
          label="Primary"
          value={theme.primary}
          onChange={(hex) => setTheme({ ...theme, primary: hex })}
        />
        <ColorPickerField
          label="Secondary"
          value={theme.secondary}
          onChange={(hex) => setTheme({ ...theme, secondary: hex })}
        />
        {(['background', 'surfaceA', 'onSurfaceA', 'surfaceB', 'onSurfaceB'] as const).map((key) => (
          <ColorPickerField
            key={`light-${key}`}
            label={`Light · ${key}`}
            value={theme.lightTheme[key]}
            onChange={(hex) => setTheme({ ...theme, lightTheme: { ...theme.lightTheme, [key]: hex } })}
          />
        ))}
        {(['background', 'surfaceA', 'onSurfaceA', 'surfaceB', 'onSurfaceB'] as const).map((key) => (
          <ColorPickerField
            key={`dark-${key}`}
            label={`Dark · ${key}`}
            value={theme.darkTheme[key]}
            onChange={(hex) => setTheme({ ...theme, darkTheme: { ...theme.darkTheme, [key]: hex } })}
          />
        ))}
        <label>
          메인 이미지
          <ImageUploader
            storagePath={`themes/${themeId ?? 'new'}/main`}
            currentUrl={theme.mainImage}
            onUploaded={(url) => setTheme({ ...theme, mainImage: url })}
          />
        </label>
      </div>
      <div style={{ marginTop: 16, display: 'flex', gap: 8 }}>
        <button onClick={handleSave}>저장</button>
        {!isNew && <button onClick={handleDelete}>삭제</button>}
      </div>

      {!isNew && (
        <>
          <section style={{ marginTop: 32 }}>
            <h2>목소리</h2>
            <div className="item-list">
              {voices.map((voice) => (
                <div key={voice.id} className="item-row">
                  <span>{voice.name}</span>
                  {voice.audioUrl ? (
                    <audio controls src={voice.audioUrl} style={{ height: 32 }} />
                  ) : (
                    <ImageUploader
                      storagePath={`voices/${voice.id}/audio`}
                      onUploaded={(url) => handleVoiceAudioUploaded(voice.id, url)}
                      accept="audio/*"
                    />
                  )}
                  <button onClick={() => handleDeleteVoice(voice.id)}>삭제</button>
                </div>
              ))}
            </div>
            <div style={{ marginTop: 8, display: 'flex', gap: 8 }}>
              <input
                placeholder="새 목소리 이름"
                value={newVoiceName}
                onChange={(e) => setNewVoiceName(e.target.value)}
              />
              <button onClick={handleAddVoice}>추가</button>
            </div>
          </section>

          {theme.unlockMethod === 'code' && (
            <section style={{ marginTop: 32 }}>
              <h2>언락 코드 발급</h2>
              <div style={{ display: 'flex', gap: 8 }}>
                <input
                  placeholder="새 코드 문자열"
                  value={newCode}
                  onChange={(e) => setNewCode(e.target.value)}
                />
                <button onClick={handleIssueCode}>발급</button>
              </div>
            </section>
          )}
        </>
      )}
    </div>
  )
}
