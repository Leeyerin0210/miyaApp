# D-Day 회차 토큰

작성일: 2026-07-27

## 배경

매년 반복되는 기념일의 회차를 지금은 제목에 손으로 적는다. `ddays` 문서에 `"미야의 1주년 기념일!"`이라고 저장돼 있고, 해가 바뀌면 사람이 `2주년`으로 고쳐야 한다. 고치는 걸 잊으면 화면이 조용히 틀린 값을 보여준다.

회차는 날짜에서 계산할 수 있는 값이므로 사람이 관리할 이유가 없다.

### 함께 드러난 표시 버그 둘

이 기능을 설계하면서 같은 코드 경로에서 버그 두 개를 찾았다. 둘 다 회차 계산에 필요한 "다음 발생일"과 같은 값을 쓰므로 함께 고친다. 따로 하면 같은 계산을 두 번 짜게 된다.

**(a) 매년 반복인데 지난 날짜를 보여준다.** `HomeViewModel.kt:121`이 남은 날짜는 다음 발생일로 계산하면서 표시용 날짜는 저장된 `date`를 그대로 쓴다. 그래서 오늘(2026-07-27) 화면에 `미야의 생일! 2026.02.10 D-198`이 뜬다. D-198은 2027-02-10을 가리키는데 날짜는 이미 지난 2026-02-10이다.

**(b) 기념일 당일에 D-DAY가 아니라 D-365가 뜬다.** `DDayCalculator.getDaysUntil`(`Calculators.kt:63`)이 `thisYearTarget.isEqual(today)`인 경우까지 내년으로 넘긴다. 정작 축하해야 하는 당일에 축하 표시가 나오지 않는다.

### 기존 구조에서 온 제약

`DDay` 모델(`Models.kt:121`)은 `date`, `repeatsYearly`, `title`, `emoji`, `imageUrl`, `order`를 갖는다. 회차를 세려면 기준점이 필요한데 지금 모델에는 없다.

관리자 웹에 테스트 러너가 없다. 같은 날짜에 작성한 [자동 리사이즈 스펙](2026-07-27-admin-upload-auto-resize-design.md)에서 `vitest`를 도입하기로 했고, 이 스펙도 그것에 기댄다.

## 결정 사항

1. **기준 연도를 별도 필드로 둔다.** `ddays/{id}.baseYear: number | null` 신설. `date`의 의미는 지금 그대로다. `date`를 최초 발생일로 재해석하는 방법도 있었으나, 기존 데이터를 손봐야 해서 필드를 새로 두는 쪽을 골랐다.
2. **제목에 `{n}` 치환 토큰을 쓴다.** 관리자가 `"미야의 {n}주년 기념일!"`이라고 쓰면 앱이 숫자를 채운다. `"{n}번째 생일"`처럼 다른 표현도 같은 방식으로 되고, 문장 어디에 넣든 자유롭다. 토큰을 쓰지 않으면 지금과 똑같이 동작한다.
3. **치환은 앱과 관리자 웹 양쪽에서 한다.** 관리자가 저장 전에 결과를 볼 수 있어야 한다.
4. **`n`이 0 이하면 토큰을 지운다.** `"0주년"`이 뜨는 것보다 낫다.
5. **표시 버그 (a)와 (b)를 함께 고친다.**

## 설계

### 데이터 모델

```
ddays/{id}
    date: string            (기존, 의미 불변)
    repeatsYearly: boolean  (기존)
    baseYear: number | null (신설)
    title: string           (기존, "{n}" 토큰을 포함할 수 있음)
    (나머지 기존 그대로)
```

`baseYear`가 없는 기존 문서는 그대로 동작한다. 토큰을 쓰지 않는 한 아무것도 달라지지 않는다.

### 순수 함수 둘

Kotlin과 TypeScript에 같은 함수를 하나씩 둔다.

```
nextOccurrence(date, repeatsYearly, today) → LocalDate
    repeatsYearly가 false면 date 그대로.
    true면 올해의 같은 월일, 그게 today보다 이전이면 내년.
    today와 같은 날이면 오늘이 곧 발생일이다. (버그 (b) 수정 지점)

occurrenceNumber(nextOccurrence, baseYear, repeatsYearly) → Int?
    repeatsYearly가 false거나 baseYear가 없으면 null.
    아니면 nextOccurrence.year - baseYear. 0 이하면 null.

applyOccurrenceToken(title, n) → String
    n이 있으면 "{n}"을 숫자로 치환.
    n이 null이면 "{n}"을 빈 문자열로 바꾸고 이중 공백을 정리.
```

Kotlin은 `DDayCalculator`(`util/Calculators.kt`)에 넣는다. 이미 D-Day 날짜 계산이 모여 있는 곳이다. TypeScript는 `admin/src/ddays/ddayText.ts`를 신설한다.

`nextOccurrence`가 나오면 `getDaysUntil`은 그것에서 파생된다. 두 계산이 어긋날 수 없도록 `getDaysUntil`을 `nextOccurrence` 위에 다시 얹는다.

### 앱

`HomeViewModel.toUi`(`HomeViewModel.kt:120`)에서:

- `dateText`를 `date`가 아니라 `nextOccurrence`로 포맷한다 → 버그 (a) 해결
- `title`에 `applyOccurrenceToken`을 적용한다
- `daysLeft`는 `nextOccurrence` 기반으로 계산한다 → 버그 (b) 해결

`HomeDDayUi`의 필드 구성은 바꾸지 않는다. 화면은 이미 완성된 문자열만 받으므로 Compose 쪽 수정은 없다.

### 관리자 웹

- "매년 반복"을 켰을 때만 **기준 연도** 입력이 나타난다. 껐을 때 보이면 무슨 값인지 오해를 부른다.
- 제목 입력 아래에 미리보기 한 줄을 둔다: `미리보기: 미야의 2주년 기념일!`
- `n`이 0 이하로 나오면 미리보기 자리에 경고를 띄운다: `기준 연도가 다음 발생 연도보다 늦거나 같아 회차가 표시되지 않습니다`
- 목록의 날짜 표시도 앱과 같은 규칙(`nextOccurrence`)을 따른다

## 검증

Kotlin은 이 저장소가 이미 쓰는 방식대로 순수 함수를 단위 테스트한다.

| 대상 | 확인 |
|---|---|
| `nextOccurrence` | 올해 미래 날짜는 올해, 지난 날짜는 내년, **오늘이면 오늘**, 반복 아니면 원본 |
| | 2/29 기준일이 평년에는 2/28로 내려앉는 것 |
| `occurrenceNumber` | 정상 계산, 반복 꺼짐 → null, `baseYear` 없음 → null, 0·음수 → null |
| `applyOccurrenceToken` | 치환, 토큰 없음, 토큰 여러 개, null일 때 공백 정리 |
| `getDaysUntil` | 당일에 0 (버그 (b) 회귀 방지) |

TypeScript는 `vitest`로 같은 표를 그대로 돌린다. 양쪽 구현이 어긋나는 것이 이 설계의 주된 위험이므로, 같은 케이스를 같은 이름으로 두어 한쪽만 고쳐지는 것을 막는다.

관리자 웹 미리보기와 홈 화면 표시는 수동으로 확인한다.

## 남는 위험

- **치환 로직이 두 언어에 복제된다.** 한쪽만 고치면 미리보기와 실제 표시가 어긋난다. 테스트 케이스를 같은 이름으로 맞추는 것 외에 구조적인 방어는 없다. 로직이 짧아서 감수한다.
- 관리자가 `{n}`을 오타로 쓰면(`{N}`, `{ n }`) 치환되지 않고 그대로 노출된다. 미리보기가 있어서 저장 전에 알아챌 수 있다.
- **`n`이 null일 때 토큰만 지우면 문장이 어색해질 수 있다.** `"미야의 {n}주년 기념일!"`은 `"미야의 주년 기념일!"`이 된다. 토큰을 그대로 노출하는 것보다는 낫다고 보고 이 동작을 고른다. 애초에 `baseYear` 없이 토큰만 쓰는 것이 설정 실수이고, 관리자 미리보기가 저장 전에 정확히 이 문장을 보여주므로 실제로 이 상태로 저장될 가능성은 낮다.
- 윤년 2/29 기념일은 평년에 2/28로 표시된다. `LocalDate.withYear`의 기본 동작이고 이 앱에서 문제될 일은 없다.
