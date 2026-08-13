/**
 * 30초를 넘는 알람 영상을 잘라 낸다.
 *
 * 앱은 재생 시 파일 전체를 메모리에서 복호화하므로 용량이 곧 RAM이다(20MB).
 * 그래서 긴 영상은 시작 지점만 기록하고 넘기는 것으로는 부족하다 — 파일 자체를
 * 줄여야 길이와 용량이 함께 풀린다.
 *
 * 재인코딩하지 않는다. 스트림 복사로 컨테이너만 다시 묶으므로 화질이 그대로이고
 * WASM에서도 빠르다. 대신 컷이 키프레임에 맞춰져 시작 지점이 몇 초 어긋날 수
 * 있는데, 알람 영상에는 문제되지 않는 수준이다.
 *
 * 코어 WASM이 30MB가 넘는다. 짧은 영상 하나 올릴 때도 받게 두면 안 되므로 이
 * 모듈 전체를 호출자가 동적으로 가져오고(VideoUploader), WASM 자체는 load()
 * 시점에 받는다. imageResize.ts가 wasm-vips를 다루는 방식과 같다.
 */
import { FFmpeg } from '@ffmpeg/ffmpeg'
import { fetchFile } from '@ffmpeg/util'
// 코어를 URL로 가져와 우리 번들에 넣는다. load()를 빈손으로 부르면 unpkg CDN에서
// 받는데, 설치한 버전과 어긋날 수 있고 네트워크가 없으면 아예 실패한다.
// ?url은 파일을 에셋으로 내보내고 경로만 돌려주므로 번들이 커지지 않는다.
//
// esm 빌드가 와야 한다. @ffmpeg/ffmpeg은 워커를 type "module"로 만들어서
// importScripts가 없고(그래서 umd 경로가 던진다), 그 실패를 받아 await import로
// 넘어간다. 아래 두 경로는 패키지 exports의 import 조건이 esm으로 보내 준다.
import coreURL from '@ffmpeg/core?url'
import wasmURL from '@ffmpeg/core/wasm?url'
import { MAX_DURATION_SEC } from './videoFocus'

/** 확장자를 유지한다. 컨테이너를 바꾸면 스트림 복사가 깨질 수 있다. */
function extensionOf(name: string): string {
  const ext = name.split('.').pop()
  return ext && ext !== name ? ext.toLowerCase() : 'mp4'
}

export async function trimVideo(file: File, startSec: number): Promise<File> {
  const ffmpeg = new FFmpeg()
  await ffmpeg.load({ coreURL, wasmURL })

  const ext = extensionOf(file.name)
  const input = `input.${ext}`
  const output = `output.${ext}`

  try {
    await ffmpeg.writeFile(input, await fetchFile(file))
    await ffmpeg.exec([
      // -ss를 -i 앞에 두어 입력 단계에서 빠르게 탐색한다.
      '-ss', String(startSec),
      '-i', input,
      '-t', String(MAX_DURATION_SEC),
      '-c', 'copy',
      // 잘라낸 앞부분 때문에 타임스탬프가 음수로 시작하면 재생이 어긋난다.
      '-avoid_negative_ts', 'make_zero',
      output,
    ])

    const data = await ffmpeg.readFile(output)
    // readFile은 Uint8Array를 돌려주는데 ArrayBufferLike를 물고 있어 그대로
    // File에 넣을 수 없다. ArrayBuffer를 확실히 쥔 사본으로 옮긴다.
    const bytes = data as Uint8Array
    const copy = new Uint8Array(bytes.byteLength)
    copy.set(bytes)

    return new File([copy.buffer], file.name, { type: file.type || `video/${ext}` })
  } finally {
    ffmpeg.terminate()
  }
}
