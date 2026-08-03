// PSD → 스케줄표 정적 에셋.
//
// 런타임에 PSD를 읽지 않는 이유는 설계 문서에 적어 뒀다(36MB 파싱 비용, 레이어
// 효과 재현 불가). 대신 디자인이 바뀌면 이 스크립트를 다시 돌린다.
//
// 사용법: node extract-schedule-assets.mjs "C:/경로/미야 스케쥴표.psd"
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { initializeCanvas, readPsd } from "ag-psd";
import { PNG } from "pngjs";

const __dirname = dirname(fileURLToPath(import.meta.url));
const OUT = join(__dirname, "..", "admin", "src", "schedule-image", "assets");

// ag-psd는 ImageData를 만들 때 canvas를 거친다. 픽셀 버퍼만 있으면 되므로
// createImageData만 구현한 껍데기를 준다 — 네이티브 node-canvas를 피한다.
initializeCanvas((width, height) => ({
  width, height,
  getContext: () => ({
    createImageData: (w, h) => ({ width: w, height: h, data: new Uint8ClampedArray(w * h * 4) }),
  }),
}));

const psdPath = process.argv[2];
if (!psdPath) {
  console.error('사용법: node extract-schedule-assets.mjs "<PSD 경로>"');
  process.exit(1);
}

const psd = readPsd(readFileSync(psdPath), {
  useImageData: true, skipCompositeImageData: true, skipThumbnail: true,
});

/**
 * 이름/조건으로 자식을 정확히 하나 찾는다.
 *
 * 이 스크립트는 디자인이 바뀔 때마다 다시 돌린다는 전제로 만들었다(파일 맨 위
 * 주석 참고). 그런데 정작 레이어 이름이 바뀌는 게 가장 흔한 변경이다 — 그냥
 * .find()를 쓰면 undefined가 조용히 흘러가다 한참 뒤 엉뚱한 줄에서
 * "Cannot read properties of undefined"로 죽고, 뭐가 없어졌는지 알 수 없다.
 * 여러 개가 걸리는 것도 같은 무게의 문제다 — 이름/크기가 겹치는 레이어가
 * 새로 생기면 어느 게 골라질지 우연에 맡겨진다. 둘 다 여기서 바로 밝힌다.
 * revoke-storage-tokens.mjs의 assertMiyaProject()와 같은 원칙.
 */
function findUnique(items, predicate, description) {
  const matches = items.filter(predicate);
  if (matches.length === 0) {
    throw new Error(`레이어를 찾지 못했다: ${description}. PSD의 레이어 이름이나 구조가 바뀌었는지 확인할 것.`);
  }
  if (matches.length > 1) {
    throw new Error(
      `레이어가 여러 개 걸렸다(${matches.length}개): ${description}. `
      + `이름이나 크기가 겹치는 레이어가 새로 생기지 않았는지 확인할 것.`,
    );
  }
  return matches[0];
}

const DAYS = [
  ["월요일", "mon"], ["화요일", "tue"], ["수요일", "wed"], ["목요일", "thu"],
  ["금요일", "fri"], ["토요일", "sat"], ["일요일", "sun"],
];

const root = psd.children[0].children;            // "아트보드 1"
const bgGroup = findUnique(root, (c) => c.name === "배경", '최상위의 "배경" 그룹');
const onlineGroup = findUnique(root, (c) => c.name === "온라인", '최상위의 "온라인" 그룹');
const offlineGroup = findUnique(
  onlineGroup.children, (c) => c.name === "오프라인", '"온라인" 안의 "오프라인" 그룹',
);
const receiptGroup = findUnique(root, (c) => c.name === "영수증", '최상위의 "영수증" 그룹');

mkdirSync(OUT, { recursive: true });

// 콘솔에 찍을 실제 산출 PNG 개수. 하드코딩하면 나중에 카드 하나가 빠졌을 때도
// "17개"라고 거짓말로 안심시킨다 — 직접 쓴 만큼만 센다.
let pngCount = 0;

function savePng(layer, file) {
  const w = layer.right - layer.left;
  const h = layer.bottom - layer.top;
  const png = new PNG({ width: w, height: h });
  png.data = Buffer.from(layer.imageData.data);
  writeFileSync(join(OUT, file), PNG.sync.write(png));
  pngCount += 1;
  return { x: layer.left, y: layer.top, w, h };
}

// 그레이디언트 칠 레이어는 픽셀이 없다(vectorFill에 정의만 있다). 직접 그린다.
// angle 0 = 좌→우. 아트가 multiply로 얹히므로 이 명암이 아트를 왼쪽으로
// 어둡게 녹이는 역할을 한다 — 빠뜨리면 합성이 전혀 달라 보인다.
function writeBase(gradLayer) {
  const { colorStops, scale, offset, angle } = gradLayer.vectorFill;

  // 각도를 실제로 확인한다. 아래 픽셀 루프는 가로(0도) 그레이디언트만 계산할
  // 줄 안다 — 회전된 그레이디언트가 들어오면 그 사실을 모른 채 조용히 틀린
  // 그림을 만든다. 회전 지원을 새로 짜는 대신, 여기서 멈춰서 사람이 보게 한다.
  if (angle) {
    throw new Error(
      `"그레이디언트 칠 1"의 각도가 ${angle}도다. 이 스크립트는 가로(0도) `
      + "그레이디언트만 처리한다 — writeBase()에 회전 처리를 새로 넣어야 한다.",
    );
  }

  // colorStops의 배열 순서가 아니라 location(그레이디언트 위의 위치, 0~1)으로
  // from/to를 정한다. 배열 순서는 ag-psd가 보장하는 값이 아니라서, 순서가
  // 뒤집혀 들어오면 그러데이션 방향도 조용히 뒤집힌다.
  const stops = [...colorStops].sort((a, b) => a.location - b.location);
  const [from, to] = stops;

  const png = new PNG({ width: 1920, height: 1080 });
  const span = 1920 * scale;
  const start = 1920 * (0.5 + offset.x) - span / 2;
  for (let x = 0; x < 1920; x += 1) {
    const t = Math.min(1, Math.max(0, (x - start) / span));
    const r = from.color.r + (to.color.r - from.color.r) * t;
    const g = from.color.g + (to.color.g - from.color.g) * t;
    const b = from.color.b + (to.color.b - from.color.b) * t;
    for (let y = 0; y < 1080; y += 1) {
      const i = (y * 1920 + x) * 4;
      png.data[i] = Math.round(r);
      png.data[i + 1] = Math.round(g);
      png.data[i + 2] = Math.round(b);
      png.data[i + 3] = 255;
    }
  }
  writeFileSync(join(OUT, "base.png"), PNG.sync.write(png));
  pngCount += 1;
}

// 텍스트 레이어는 이름이 곧 내용이라 이름으로 못 찾는다. 크기로 가른다.
// 크기가 없거나 겹치면 findUnique가 어느 요일의 어느 텍스트인지 밝히며 죽는다.
function classifyBySize(textLayers, dayLabel) {
  const pick = (size, label) => findUnique(
    textLayers, (l) => Math.round(l.text.style.fontSize) === size,
    `${dayLabel} 텍스트 그룹의 ${label}(폰트 크기 ${size} 근처)`,
  );
  return {
    title: pick(33, "제목"),
    subtitle: pick(21, "부제목"),
    time: pick(19, "시간"),
  };
}

function textBox(layer) {
  const s = layer.text.style;
  const c = s.fillColor;
  const hex = `#${[c.r, c.g, c.b].map((v) => Math.round(v).toString(16).padStart(2, "0")).join("")}`;
  return {
    x: layer.left, y: layer.top, w: layer.right - layer.left,
    size: Number(s.fontSize.toFixed(2)), color: hex,
  };
}

const positions = { canvas: { width: 1920, height: 1080 }, cards: {} };

writeBase(
  findUnique(bgGroup.children, (c) => c.name === "그레이디언트 칠 1", '"배경" 안의 "그레이디언트 칠 1" 레이어'),
);
// BG는 캔버스보다 1px 크고 (-1,-1)에서 시작한다. 좌표를 기록해 두지 않으면
// 합성할 때 1px씩 밀린다.
positions.overlay = savePng(
  findUnique(bgGroup.children, (c) => c.name === "BG", '"배경" 안의 "BG" 레이어'),
  "overlay.png",
);

for (const [ko, en] of DAYS) {
  const on = findUnique(
    onlineGroup.children, (c) => c.name === ko && !Array.isArray(c.children),
    `"온라인" 안의 "${ko}" ON 카드 레이어`,
  );
  const off = findUnique(
    offlineGroup.children, (c) => c.name === ko && !Array.isArray(c.children),
    `"오프라인" 안의 "${ko}" OFF 카드 레이어`,
  );
  const box = savePng(on, `card-${en}-on.png`);
  savePng(off, `card-${en}-off.png`);

  const textGroup = findUnique(
    onlineGroup.children, (c) => c.name === `${ko}_텍스트`,
    `"온라인" 안의 "${ko}_텍스트" 그룹`,
  );
  const { title, subtitle, time } = classifyBySize(textGroup.children.filter((l) => l.text), ko);
  positions.cards[en] = {
    ...box,
    title: textBox(title), subtitle: textBox(subtitle), time: textBox(time),
  };
}

const receiptLayer = findUnique(
  receiptGroup.children, (c) => !c.text && c.name === "영수증", '"영수증" 그룹 안의 "영수증" 레이어',
);
positions.receipt = savePng(receiptLayer, "receipt.png");

const receiptTexts = receiptGroup.children.filter((l) => l.text);
positions.dateRange = textBox(
  findUnique(receiptTexts, (l) => l.name === "날짜칸", '"영수증" 그룹의 "날짜칸" 텍스트'),
);

const greeting = findUnique(
  receiptTexts, (l) => l.text.style.font.name === "SBAggroL",
  '"영수증" 그룹의 SBAggroL 폰트 텍스트(인사말)',
);
// lineHeight만 손으로 넣는다. PSD가 기록한 leading(125.35)은 텍스트 레이어의 변형
// 이전 좌표계 값이라 캔버스 위 줄 간격으로 그대로 쓸 수 없다. 대신 레이어 상자에서
// 되짚었다 — 세 줄이 높이 110px에 들어가므로 줄 간격은 (110 - 글자높이) / 2 ≈ 41이다.
// 인사말 줄 간격이 눈에 띄게 어긋나면 이 값을 먼저 의심할 것.
positions.greeting = { ...textBox(greeting), lineHeight: 41 };

const pictureBy = findUnique(
  receiptTexts, (l) => l.text.style.font.name.startsWith("BlackHanSans"),
  '"영수증" 그룹의 BlackHanSans 폰트 텍스트(그림 출처)',
);
positions.pictureBy = textBox(pictureBy);

writeFileSync(join(OUT, "positions.json"), `${JSON.stringify(positions, null, 2)}\n`);

console.log(`에셋 ${pngCount}개와 positions.json을 ${OUT}에 썼다.`);
