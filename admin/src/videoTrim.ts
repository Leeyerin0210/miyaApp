/**
 * 알람 영상을 상한 안으로 들여보낸다 — 길이는 30초, 용량은 20MB.
 *
 * 앱은 재생 시 파일 전체를 메모리에서 복호화하므로 용량이 곧 RAM이다. 길이와
 * 용량은 별개의 문제라 각각 걸릴 수 있고, 둘 다 걸릴 수도 있다.
 *
 *   1. 길이가 넘으면([needsCut]) 스트림 복사로 30초를 떼어 낸다. 화질이
 *      그대로고 WASM에서도 빠르다. 여기서 용량까지 들어오면 끝난다.
 *   2. 그래도 용량이 넘으면 재인코딩해 줄인다. 복사는 길이만 줄이고 데이터
 *      밀도는 그대로라, 비트레이트가 높은 원본은 30초여도 상한을 넘는다.
 *
 * 길이는 괜찮고 용량만 넘는 영상은 1단계 없이 2단계로 바로 간다.
 *
 * 2단계는 단일 스레드 WASM에서 도는 x264라 30초에 1~3분이 걸릴 수 있다.
 * 그래서 [onProgress]로 진행 상황을 알린다. 대부분의 영상은 2단계까지 오지
 * 않으므로 이 비용은 실제로 필요한 경우에만 든다.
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
import { encodeSize, MAX_DURATION_SEC } from './videoFocus'

/** 재인코딩 화질. 낮을수록 좋고 크다. 26은 알람 영상에서 눈에 띄지 않는 선이다. */
const CRF = '26'

/** 인코딩 속도. WASM에서 기본값을 쓰면 몇 배로 느려진다. */
const PRESET = 'veryfast'

export interface TrimProgress {
  /** copy는 즉시 끝나고, encode만 오래 걸린다. */
  stage: 'copy' | 'encode'
  /** 0~1. encode 단계에서만 의미가 있다. */
  ratio: number
}

export interface TrimOptions {
  startSec: number
  /**
   * 길이를 줄여야 하는가.
   *
   * false면 복사 단계를 건너뛰고 바로 인코딩한다. 길이가 이미 상한 안이면
   * 복사해 봐야 같은 파일이 하나 더 생길 뿐이고, 45MB짜리를 WASM 힙에 두 벌
   * 올리는 셈이라 메모리만 위험해진다.
   */
  needsCut: boolean
  /** 이 크기를 넘으면 재인코딩으로 넘어간다. */
  maxBytes: number
  /** 재인코딩 목표 해상도 계산용. 모르면 0으로 넘긴다. */
  videoWidth: number
  videoHeight: number
  onProgress?: (progress: TrimProgress) => void
}

/** 확장자를 유지한다. 컨테이너를 바꾸면 스트림 복사가 깨질 수 있다. */
function extensionOf(name: string): string {
  const ext = name.split('.').pop()
  return ext && ext !== name ? ext.toLowerCase() : 'mp4'
}

/**
 * ffmpeg의 가상 파일 시스템에서 꺼낸 바이트를 우리가 쥔 사본으로 옮긴다.
 *
 * readFile이 돌려주는 뷰는 워커 메모리를 물고 있어, terminate 뒤에도 쓰려면
 * 떼어 두어야 한다. 반환 타입도 FileData라 여기서 한 번만 좁힌다.
 *
 * ArrayBuffer를 직접 만들어 쥔다. 그냥 Uint8Array로 두면 ArrayBufferLike로
 * 넓어져서, SharedArrayBuffer일 수도 있다는 이유로 File 생성자가 받지 않는다.
 */
function toBytes(data: unknown): Uint8Array<ArrayBuffer> {
  const raw = data as Uint8Array
  const copy = new Uint8Array(new ArrayBuffer(raw.byteLength))
  copy.set(raw)
  return copy
}

export async function trimVideo(file: File, options: TrimOptions): Promise<File> {
  const { startSec, needsCut, maxBytes, videoWidth, videoHeight, onProgress } = options
  const ffmpeg = new FFmpeg()

  let stage: TrimProgress['stage'] = needsCut ? 'copy' : 'encode'
  ffmpeg.on('progress', ({ progress }) => {
    onProgress?.({ stage, ratio: Math.min(1, Math.max(0, progress)) })
  })

  await ffmpeg.load({ coreURL, wasmURL })

  const ext = extensionOf(file.name)
  const input = `input.${ext}`
  const copied = `copied.${ext}`
  // 재인코딩 결과는 mp4로 고정한다. 원본 컨테이너가 h264/aac를 담지 못할 수 있다.
  const encoded = 'encoded.mp4'

  try {
    await ffmpeg.writeFile(input, await fetchFile(file))

    // 1단계 — 길이만 줄인다. 길이가 이미 상한 안이면 건너뛴다.
    let source = input
    if (needsCut) {
      await ffmpeg.exec([
        // -ss를 -i 앞에 두어 입력 단계에서 빠르게 탐색한다.
        '-ss', String(startSec),
        '-i', input,
        '-t', String(MAX_DURATION_SEC),
        '-c', 'copy',
        // 잘라낸 앞부분 때문에 타임스탬프가 음수로 시작하면 재생이 어긋난다.
        '-avoid_negative_ts', 'make_zero',
        copied,
      ])

      const copiedBytes = toBytes(await ffmpeg.readFile(copied))
      if (copiedBytes.byteLength <= maxBytes) {
        return new File([copiedBytes], file.name, {
          type: file.type || `video/${ext}`,
        })
      }
      // 잘라 둔 30초를 입력으로 삼는다. 원본보다 디코딩할 분량이 적어 빠르다.
      source = copied
    }

    // 2단계 — 용량을 줄인다.
    stage = 'encode'
    onProgress?.({ stage, ratio: 0 })

    const { width, height } = encodeSize(videoWidth, videoHeight)
    await ffmpeg.exec([
      '-i', source,
      '-vf', `scale=${width}:${height}`,
      '-c:v', 'libx264',
      '-preset', PRESET,
      '-crf', CRF,
      // 옛 기기와 브라우저가 모두 받는 픽셀 포맷.
      '-pix_fmt', 'yuv420p',
      '-c:a', 'aac',
      '-b:a', '96k',
      // moov를 앞으로 보내 첫 프레임까지 파일 전체를 읽지 않아도 되게 한다.
      '-movflags', '+faststart',
      encoded,
    ])

    const encodedBytes = toBytes(await ffmpeg.readFile(encoded))
    const baseName = file.name.replace(/\.[^.]+$/, '')
    return new File([encodedBytes], `${baseName}.mp4`, { type: 'video/mp4' })
  } finally {
    ffmpeg.terminate()
  }
}
