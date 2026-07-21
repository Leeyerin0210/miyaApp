import { useCallback, useEffect, useRef, useState } from 'react'

/**
 * 저장/발급 같은 동작의 결과를 알리는 토스트.
 * `alert()`는 흐름을 끊고 브라우저 크롬을 노출시켜 콘솔 밖으로 사용자를 내보내므로 쓰지 않는다.
 */
export function useToast() {
  const [message, setMessage] = useState<string | null>(null)
  const timer = useRef<number | undefined>(undefined)

  const showToast = useCallback((text: string) => {
    setMessage(text)
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => setMessage(null), 2600)
  }, [])

  useEffect(() => () => window.clearTimeout(timer.current), [])

  const toast = message ? (
    <div className="toast" role="status">
      {message}
    </div>
  ) : null

  return { toast, showToast }
}
