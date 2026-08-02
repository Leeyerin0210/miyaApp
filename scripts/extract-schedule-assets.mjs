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

const DAYS = [
  ["월요일", "mon"], ["화요일", "tue"], ["수요일", "wed"], ["목요일", "thu"],
  ["금요일", "fri"], ["토요일", "sat"], ["일요일", "sun"],
];

const root = psd.children[0].children;            // "아트보드 1"
const bgGroup = root.find((c) => c.name === "배경");
const onlineGroup = root.find((c) => c.name === "온라인");
const offlineGroup = onlineGroup.children.find((c) => c.name === "오프라인");
const receiptGroup = root.find((c) => c.name === "영수증");

mkdirSync(OUT, { recursive: true });

function savePng(layer, file) {
  const w = layer.right - layer.left;
  const h = layer.bottom - layer.top;
  const png = new PNG({ width: w, height: h });
  png.data = Buffer.from(layer.imageData.data);
  writeFileSync(join(OUT, file), PNG.sync.write(png));
  return { x: layer.left, y: layer.top, w, h };
}

// 그레이디언트 칠 레이어는 픽셀이 없다(vectorFill에 정의만 있다). 직접 그린다.
// angle 0 = 좌→우. 아트가 multiply로 얹히므로 이 명암이 아트를 왼쪽으로
// 어둡게 녹이는 역할을 한다 — 빠뜨리면 합성이 전혀 달라 보인다.
function writeBase(gradLayer) {
  const { colorStops, scale, offset } = gradLayer.vectorFill;
  const [from, to] = colorStops;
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
}

// 텍스트 레이어는 이름이 곧 내용이라 이름으로 못 찾는다. 크기로 가른다.
function classifyBySize(textLayers) {
  const pick = (size) => textLayers.find((l) => Math.round(l.text.style.fontSize) === size);
  return { title: pick(33), subtitle: pick(21), time: pick(19) };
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

writeBase(bgGroup.children.find((c) => c.name === "그레이디언트 칠 1"));
// BG는 캔버스보다 1px 크고 (-1,-1)에서 시작한다. 좌표를 기록해 두지 않으면
// 합성할 때 1px씩 밀린다.
positions.overlay = savePng(bgGroup.children.find((c) => c.name === "BG"), "overlay.png");

for (const [ko, en] of DAYS) {
  const on = onlineGroup.children.find((c) => c.name === ko && !Array.isArray(c.children));
  const off = offlineGroup.children.find((c) => c.name === ko);
  const box = savePng(on, `card-${en}-on.png`);
  savePng(off, `card-${en}-off.png`);

  const textGroup = onlineGroup.children.find((c) => c.name === `${ko}_텍스트`);
  const { title, subtitle, time } = classifyBySize(textGroup.children.filter((l) => l.text));
  positions.cards[en] = {
    ...box,
    title: textBox(title), subtitle: textBox(subtitle), time: textBox(time),
  };
}

const receiptLayer = receiptGroup.children.find((c) => !c.text && c.name === "영수증");
positions.receipt = savePng(receiptLayer, "receipt.png");

const receiptTexts = receiptGroup.children.filter((l) => l.text);
positions.dateRange = textBox(receiptTexts.find((l) => l.name === "날짜칸"));

const greeting = receiptTexts.find((l) => l.text.style.font.name === "SBAggroL");
positions.greeting = { ...textBox(greeting), lineHeight: 41 };

const pictureBy = receiptTexts.find((l) => l.text.style.font.name.startsWith("BlackHanSans"));
positions.pictureBy = textBox(pictureBy);

writeFileSync(join(OUT, "positions.json"), `${JSON.stringify(positions, null, 2)}\n`);

console.log(`에셋 ${17}개와 positions.json을 ${OUT}에 썼다.`);
