interface ColorPickerFieldProps {
  label: string
  value: string
  onChange: (hex: string) => void
}

/**
 * 스와치 칩 — 색 견본과 hex 값을 한 덩어리로 묶는다.
 * 테마 하나가 12개의 색을 갖기 때문에, 라벨 붙은 세로 스택 대신
 * 격자에 흘려 다섯 토큰을 한눈에 비교할 수 있는 밀도를 택했다.
 */
export function ColorPickerField({ label, value, onChange }: ColorPickerFieldProps) {
  return (
    <div className="swatch">
      <input
        className="swatch-chip"
        type="color"
        aria-label={`${label} 색 선택`}
        value={/^#[0-9a-f]{6}$/i.test(value) ? value : '#000000'}
        onChange={(e) => onChange(e.target.value.toUpperCase())}
      />
      <label className="swatch-text">
        <span>{label}</span>
        <input
          className="swatch-hex"
          value={value}
          spellCheck={false}
          placeholder="#000000"
          onChange={(e) => onChange(e.target.value)}
        />
      </label>
    </div>
  )
}
