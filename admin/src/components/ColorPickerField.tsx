interface ColorPickerFieldProps {
  label: string
  value: string
  onChange: (hex: string) => void
}

export function ColorPickerField({ label, value, onChange }: ColorPickerFieldProps) {
  return (
    <label>
      {label}
      <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
        <input type="color" value={value || '#000000'} onChange={(e) => onChange(e.target.value)} />
        <input type="text" value={value} onChange={(e) => onChange(e.target.value)} placeholder="#C5A059" />
      </div>
    </label>
  )
}
