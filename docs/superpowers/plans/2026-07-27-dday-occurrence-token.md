# D-Day 회차 토큰 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 매년 반복되는 기념일의 회차를 사람이 제목에 손으로 적지 않고 앱이 계산해 채우게 한다. 같은 계산에 걸린 표시 버그 둘을 함께 고친다.

**Architecture:** `nextOccurrence` → `occurrenceNumber` → `applyOccurrenceToken` 세 순수 함수를 Kotlin과 TypeScript에 각각 둔다. 앱은 홈 화면에서, 관리자 웹은 저장 전 미리보기에서 같은 규칙을 쓴다. `DDay` 모델에 `baseYear`를 더하고 `date`의 의미는 건드리지 않는다.

**Tech Stack:** Kotlin, Jetpack Compose, JUnit4 / TypeScript, React 19, vitest

## Global Constraints

- 치환 토큰은 정확히 **`{n}`** 이다. 대소문자·공백 변형은 지원하지 않는다.
- `repeatsYearly`가 꺼져 있거나 `baseYear`가 없거나 `n ≤ 0`이면 **토큰을 빈 문자열로 지우고 이중 공백을 정리**한다.
- `baseYear`는 `ddays/{id}.baseYear`에 숫자로 저장한다. 없으면 `null`.
- `date`의 의미는 지금 그대로다. 재해석하지 않는다.
- 기존 문서는 `baseYear` 없이 그대로 동작해야 한다. 토큰을 쓰지 않는 한 화면이 달라지지 않는다.
- Kotlin 테스트는 이 저장소의 기존 방식을 따른다 — 순수 함수를 분리해 JUnit4로 검증(`ThemeDocMappingTest` 참고), 테스트 이름은 백틱 한국어 문장.
- `vitest`는 [리사이즈 계획](2026-07-27-admin-upload-auto-resize.md)의 Task 1에서 도입된다. 이 계획의 Task 4는 그것에 의존한다.

---

### Task 1: Kotlin 순수 함수

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/util/Calculators.kt:51-70`
- Test: `app/src/test/java/com/nemuria/miya/util/DDayCalculatorTest.kt` (신규)

**Interfaces:**
- Consumes: 없음
- Produces:
  - `DDayCalculator.nextOccurrence(date: LocalDate, repeatsYearly: Boolean, today: LocalDate): LocalDate`
  - `DDayCalculator.occurrenceNumber(next: LocalDate, baseYear: Int?, repeatsYearly: Boolean): Int?`
  - `DDayCalculator.applyOccurrenceToken(title: String, n: Int?): String`
  - `DDayCalculator.getDaysUntil(targetDate: LocalDate, today: LocalDate): Long` (기존 시그니처 유지, 동작 수정)

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/nemuria/miya/util/DDayCalculatorTest.kt`:

```kotlin
package com.nemuria.miya.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DDayCalculatorTest {

    private val today = LocalDate.of(2026, 7, 27)

    @Test
    fun `매년 반복이 아니면 저장된 날짜를 그대로 쓴다`() {
        val date = LocalDate.of(2026, 2, 10)
        assertEquals(date, DDayCalculator.nextOccurrence(date, repeatsYearly = false, today = today))
    }

    @Test
    fun `올해 아직 안 온 날은 올해가 다음 발생일이다`() {
        val date = LocalDate.of(2020, 9, 6)
        assertEquals(
            LocalDate.of(2026, 9, 6),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `올해 이미 지난 날은 내년이 다음 발생일이다`() {
        val date = LocalDate.of(2020, 2, 10)
        assertEquals(
            LocalDate.of(2027, 2, 10),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `오늘이 기념일이면 다음 발생일은 오늘이다`() {
        val date = LocalDate.of(2020, 7, 27)
        assertEquals(today, DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today))
    }

    @Test
    fun `당일에는 D-DAY다`() {
        // 예전에는 당일을 내년으로 넘겨서 정작 축하하는 날에 D-365가 떴다.
        assertEquals(0L, DDayCalculator.getDaysUntil(LocalDate.of(2020, 7, 27), today))
    }

    @Test
    fun `윤년 기념일은 평년에 2월 28일로 내려앉는다`() {
        val date = LocalDate.of(2020, 2, 29)
        assertEquals(
            LocalDate.of(2027, 2, 28),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `회차는 다음 발생 연도에서 기준 연도를 뺀 값이다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertEquals(2, DDayCalculator.occurrenceNumber(next, baseYear = 2024, repeatsYearly = true))
    }

    @Test
    fun `매년 반복이 아니면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2024, repeatsYearly = false))
    }

    @Test
    fun `기준 연도가 없으면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = null, repeatsYearly = true))
    }

    @Test
    fun `기준 연도가 다음 발생 연도 이상이면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2026, repeatsYearly = true))
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2030, repeatsYearly = true))
    }

    @Test
    fun `토큰을 회차로 바꾼다`() {
        assertEquals(
            "미야의 2주년 기념일!",
            DDayCalculator.applyOccurrenceToken("미야의 {n}주년 기념일!", 2),
        )
    }

    @Test
    fun `토큰이 없으면 제목을 그대로 둔다`() {
        assertEquals("미야의 생일!", DDayCalculator.applyOccurrenceToken("미야의 생일!", 2))
        assertEquals("미야의 생일!", DDayCalculator.applyOccurrenceToken("미야의 생일!", null))
    }

    @Test
    fun `토큰이 여러 개면 전부 바꾼다`() {
        assertEquals("2주년 - 2번째", DDayCalculator.applyOccurrenceToken("{n}주년 - {n}번째", 2))
    }

    @Test
    fun `회차가 없으면 토큰을 지우고 공백을 정리한다`() {
        assertEquals("미야의 기념일!", DDayCalculator.applyOccurrenceToken("미야의 {n} 기념일!", null))
    }
}
```

- [ ] **Step 2: 테스트 실행해서 실패 확인**

Run: `./gradlew :app:testDebugUnitTest --tests "*DDayCalculatorTest*"`
Expected: 컴파일 실패 — `nextOccurrence`, `occurrenceNumber`, `applyOccurrenceToken` 이 없음

- [ ] **Step 3: DDayCalculator 구현**

`app/src/main/java/com/nemuria/miya/util/Calculators.kt`의 `object DDayCalculator` 전체를 아래로 바꾼다.

```kotlin
object DDayCalculator {
    /** 제목에 쓰는 회차 치환 토큰. */
    const val OCCURRENCE_TOKEN = "{n}"

    fun getDaysSince(
        startDate: LocalDate,
        today: LocalDate,
    ): Long = ChronoUnit.DAYS.between(startDate, today) + 1

    /**
     * 다음에 이 기념일이 오는 날.
     *
     * 오늘이 바로 그 날이면 오늘을 돌려준다. 예전에는 당일도 내년으로 넘겨서
     * 정작 축하해야 하는 날에 D-365가 떴다.
     */
    fun nextOccurrence(
        date: LocalDate,
        repeatsYearly: Boolean,
        today: LocalDate,
    ): LocalDate {
        if (!repeatsYearly) return date
        // 윤년 2/29는 평년에 2/28로 내려앉는다. LocalDate.withYear의 기본 동작이다.
        val thisYear = date.withYear(today.year)
        return if (thisYear.isBefore(today)) thisYear.plusYears(1) else thisYear
    }

    fun getDaysUntil(
        targetDate: LocalDate,
        today: LocalDate,
    ): Long = ChronoUnit.DAYS.between(today, nextOccurrence(targetDate, repeatsYearly = true, today = today))

    /**
     * 몇 번째 기념일인지. 셀 수 없으면 null.
     *
     * 0 이하도 null로 본다. "0주년"이 뜨는 것보다 토큰이 사라지는 편이 낫다.
     */
    fun occurrenceNumber(
        next: LocalDate,
        baseYear: Int?,
        repeatsYearly: Boolean,
    ): Int? {
        if (!repeatsYearly || baseYear == null) return null
        val n = next.year - baseYear
        return if (n > 0) n else null
    }

    /**
     * 제목의 토큰을 회차로 바꾼다.
     *
     * 회차가 없으면 토큰을 지운다. "미야의 {n}주년"이 "미야의 주년"이 되어 어색할
     * 수 있지만, 토큰을 그대로 노출하는 것보다는 낫다. 관리자 웹 미리보기가 저장
     * 전에 이 문장을 그대로 보여준다.
     */
    fun applyOccurrenceToken(
        title: String,
        n: Int?,
    ): String {
        if (!title.contains(OCCURRENCE_TOKEN)) return title
        return title.replace(OCCURRENCE_TOKEN, n?.toString() ?: "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }
}
```

- [ ] **Step 4: 테스트 실행해서 통과 확인**

Run: `./gradlew :app:testDebugUnitTest --tests "*DDayCalculatorTest*"`
Expected: PASS, 14 tests

- [ ] **Step 5: 전체 단위 테스트로 회귀 확인**

Run: `./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL. `getDaysUntil`의 동작이 바뀌었으므로 이걸 쓰는 다른 테스트가 있으면 여기서 드러난다.

- [ ] **Step 6: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/util/Calculators.kt app/src/test/java/com/nemuria/miya/util/DDayCalculatorTest.kt
git commit -m "fix: 기념일 당일에 D-DAY가 뜨게 하고 회차 계산을 더한다"
```

---

### Task 2: baseYear를 모델과 저장소에 싣는다

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt:121-129`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/DDayRepositoryImpl.kt:23-31`

**Interfaces:**
- Consumes: 없음
- Produces: `DDay.baseYear: Int?` — Task 3이 쓴다.

- [ ] **Step 1: 모델에 필드 추가**

`Models.kt`의 `data class DDay`를 바꾼다.

```kotlin
data class DDay(
    val id: String = "",
    val emoji: String,
    val title: String,
    val date: java.time.LocalDate,
    val repeatsYearly: Boolean,
    /** 회차를 세는 기준 연도. 없으면 제목의 {n} 토큰이 채워지지 않는다. */
    val baseYear: Int? = null,
    val imageUrl: String? = null,
    val order: Int = 0,
)
```

기본값 `null`을 주므로 이 클래스를 만드는 다른 코드는 고치지 않아도 된다.

- [ ] **Step 2: 저장소에서 읽는다**

`DDayRepositoryImpl.kt`의 `DDay(...)` 생성부에 한 줄 더한다. `repeatsYearly` 바로 아래에 넣는다.

```kotlin
                            baseYear = doc.getLong("baseYear")?.toInt(),
```

Firestore 숫자는 `Long`으로 온다. 필드가 없으면 `null`이고, 그게 곧 "회차를 세지 않는다"는 뜻이다.

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/domain/model/Models.kt app/src/main/java/com/nemuria/miya/data/repository/DDayRepositoryImpl.kt
git commit -m "feat: D-Day에 회차 기준 연도를 싣는다"
```

---

### Task 3: 홈 화면에 반영

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt:120-135`

**Interfaces:**
- Consumes: Task 1의 `nextOccurrence`/`occurrenceNumber`/`applyOccurrenceToken`, Task 2의 `DDay.baseYear`
- Produces: 없음. `HomeDDayUi`의 필드 구성은 바꾸지 않으므로 Compose 쪽 수정이 없다.

- [ ] **Step 1: toUi를 바꾼다**

`HomeViewModel.kt`의 `private fun DDay.toUi(today: LocalDate): HomeDDayUi?` 전체를 아래로 바꾼다.

```kotlin
    private fun DDay.toUi(today: LocalDate): HomeDDayUi? {
        // 표시 날짜와 남은 날짜가 같은 값에서 나와야 한다. 예전에는 남은 날짜만
        // 다음 발생일로 계산하고 날짜는 저장된 값을 그대로 써서, 매년 반복 일정이
        // "2026.02.10 D-198"처럼 지난 날짜에 미래 카운트를 달고 있었다.
        val occurrence = DDayCalculator.nextOccurrence(date, repeatsYearly, today)
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, occurrence)
        if (daysLeft < 0) return null // 지난 일회성 이벤트는 숨김
        val n = DDayCalculator.occurrenceNumber(occurrence, baseYear, repeatsYearly)
        return HomeDDayUi(
            emoji = emoji,
            title = DDayCalculator.applyOccurrenceToken(title, n),
            dateText = "${occurrence.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))} (${occurrence.dayOfWeek.koreanShort()})",
            daysLeft = daysLeft,
            imageUrl = imageUrl,
        )
    }
```

`repeatsYearly`가 꺼진 일회성 이벤트는 `nextOccurrence`가 `date`를 그대로 돌려주므로 동작이 예전과 같다.

- [ ] **Step 2: 컴파일과 전체 테스트**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt
git commit -m "fix: 매년 반복 일정이 다음 발생일을 보여주고 회차를 채운다"
```

---

### Task 4: TypeScript 순수 함수

**Files:**
- Create: `admin/src/ddays/ddayText.ts`
- Test: `admin/src/ddays/ddayText.test.ts`

**Interfaces:**
- Consumes: 없음
- Produces:
  - `nextOccurrence(dateStr: string, repeatsYearly: boolean, today: Date): Date | null`
  - `occurrenceNumber(next: Date | null, baseYear: number | null, repeatsYearly: boolean): number | null`
  - `applyOccurrenceToken(title: string, n: number | null): string`

Kotlin과 **같은 케이스를 같은 이름으로** 둔다. 한쪽만 고쳐지는 것을 막는 유일한 방어다.

- [ ] **Step 1: 실패하는 테스트 작성**

`admin/src/ddays/ddayText.test.ts`:

```ts
import { describe, expect, test } from 'vitest'
import { applyOccurrenceToken, nextOccurrence, occurrenceNumber } from './ddayText'

const today = new Date(2026, 6, 27) // 2026-07-27

describe('nextOccurrence', () => {
  test('매년 반복이 아니면 저장된 날짜를 그대로 쓴다', () => {
    expect(nextOccurrence('2026-02-10', false, today)).toEqual(new Date(2026, 1, 10))
  })

  test('올해 아직 안 온 날은 올해가 다음 발생일이다', () => {
    expect(nextOccurrence('2020-09-06', true, today)).toEqual(new Date(2026, 8, 6))
  })

  test('올해 이미 지난 날은 내년이 다음 발생일이다', () => {
    expect(nextOccurrence('2020-02-10', true, today)).toEqual(new Date(2027, 1, 10))
  })

  test('오늘이 기념일이면 다음 발생일은 오늘이다', () => {
    expect(nextOccurrence('2020-07-27', true, today)).toEqual(new Date(2026, 6, 27))
  })

  test('날짜 형식이 어긋나면 null', () => {
    expect(nextOccurrence('', true, today)).toBeNull()
    expect(nextOccurrence('2020-13', true, today)).toBeNull()
  })
})

describe('occurrenceNumber', () => {
  test('회차는 다음 발생 연도에서 기준 연도를 뺀 값이다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2024, true)).toBe(2)
  })

  test('매년 반복이 아니면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2024, false)).toBeNull()
  })

  test('기준 연도가 없으면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), null, true)).toBeNull()
  })

  test('기준 연도가 다음 발생 연도 이상이면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2026, true)).toBeNull()
    expect(occurrenceNumber(new Date(2026, 8, 6), 2030, true)).toBeNull()
  })

  test('다음 발생일이 없으면 회차가 없다', () => {
    expect(occurrenceNumber(null, 2024, true)).toBeNull()
  })
})

describe('applyOccurrenceToken', () => {
  test('토큰을 회차로 바꾼다', () => {
    expect(applyOccurrenceToken('미야의 {n}주년 기념일!', 2)).toBe('미야의 2주년 기념일!')
  })

  test('토큰이 없으면 제목을 그대로 둔다', () => {
    expect(applyOccurrenceToken('미야의 생일!', 2)).toBe('미야의 생일!')
    expect(applyOccurrenceToken('미야의 생일!', null)).toBe('미야의 생일!')
  })

  test('토큰이 여러 개면 전부 바꾼다', () => {
    expect(applyOccurrenceToken('{n}주년 - {n}번째', 2)).toBe('2주년 - 2번째')
  })

  test('회차가 없으면 토큰을 지우고 공백을 정리한다', () => {
    expect(applyOccurrenceToken('미야의 {n} 기념일!', null)).toBe('미야의 기념일!')
  })
})
```

- [ ] **Step 2: 테스트 실행해서 실패 확인**

Run: `npm --prefix admin run test`
Expected: FAIL — `Failed to resolve import "./ddayText"`

- [ ] **Step 3: 구현**

`admin/src/ddays/ddayText.ts`:

```ts
/**
 * D-Day 제목과 날짜 규칙. 앱의 DDayCalculator와 같은 동작이어야 한다.
 *
 * 두 언어에 같은 로직이 있는 것이 이 기능의 주된 위험이라, 테스트 케이스 이름을
 * 양쪽에서 맞춰 둔다. 한쪽만 고치면 관리자 미리보기와 실제 표시가 어긋난다.
 */

/** 제목에 쓰는 회차 치환 토큰. */
export const OCCURRENCE_TOKEN = '{n}'

/** 다음에 이 기념일이 오는 날. 오늘이 그 날이면 오늘. */
export function nextOccurrence(
  dateStr: string,
  repeatsYearly: boolean,
  today: Date,
): Date | null {
  const [y, m, d] = dateStr.split('-').map(Number)
  if (!y || !m || !d || m > 12 || d > 31) return null
  if (!repeatsYearly) return new Date(y, m - 1, d)

  const midnight = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const thisYear = new Date(today.getFullYear(), m - 1, d)
  if (thisYear.getTime() < midnight.getTime()) return new Date(today.getFullYear() + 1, m - 1, d)
  return thisYear
}

/** 몇 번째 기념일인지. 셀 수 없으면 null. 0 이하도 null. */
export function occurrenceNumber(
  next: Date | null,
  baseYear: number | null,
  repeatsYearly: boolean,
): number | null {
  if (!next || !repeatsYearly || baseYear == null) return null
  const n = next.getFullYear() - baseYear
  return n > 0 ? n : null
}

/** 제목의 토큰을 회차로 바꾼다. 회차가 없으면 토큰을 지운다. */
export function applyOccurrenceToken(title: string, n: number | null): string {
  if (!title.includes(OCCURRENCE_TOKEN)) return title
  return title
    .split(OCCURRENCE_TOKEN)
    .join(n === null ? '' : String(n))
    .replace(/\s{2,}/g, ' ')
    .trim()
}
```

- [ ] **Step 4: 테스트 실행해서 통과 확인**

Run: `npm --prefix admin run test`
Expected: PASS

- [ ] **Step 5: 린트와 빌드**

Run: `npm --prefix admin run lint && npm --prefix admin run build`
Expected: 오류 없음

- [ ] **Step 6: 커밋**

```bash
git add admin/src/ddays/ddayText.ts admin/src/ddays/ddayText.test.ts
git commit -m "feat: 관리자 웹에 D-Day 회차 계산 규칙을 더한다"
```

---

### Task 5: 관리자 웹 폼에 기준 연도와 미리보기

**Files:**
- Modify: `admin/src/ddays/DDaysPage.tsx`

**Interfaces:**
- Consumes: Task 4의 `nextOccurrence`, `occurrenceNumber`, `applyOccurrenceToken`
- Produces: 없음

- [ ] **Step 1: import와 폼 상태에 baseYear 추가**

파일 위 import에 한 줄 더한다.

```ts
import { applyOccurrenceToken, nextOccurrence, occurrenceNumber } from './ddayText'
```

`DDayDoc` 인터페이스에 필드를 더한다 (`repeatsYearly: boolean` 아래).

```ts
  baseYear: number | null
```

`EMPTY_FORM`을 바꾼다.

```ts
const EMPTY_FORM = { emoji: '', title: '', date: '', repeatsYearly: false, baseYear: '', order: 0, mainImage: '' }
```

폼에서는 문자열로 들고 있다가 저장할 때 숫자로 바꾼다. 빈 입력과 0을 구분하기 위해서다.

- [ ] **Step 2: 저장과 편집에 baseYear를 싣는다**

`handleSubmit`의 `payload`에 한 줄 더한다.

```ts
      baseYear: form.baseYear.trim() === '' ? null : Number(form.baseYear),
```

`startEdit`의 `setForm`에도 한 줄 더한다.

```ts
      baseYear: dday.baseYear == null ? '' : String(dday.baseYear),
```

- [ ] **Step 3: 미리보기를 계산한다**

컴포넌트 안, `handleSubmit` 위에 둔다.

```ts
  // 저장 전에 결과를 보여준다. 토큰을 처음 쓰는 사람이 앱을 열어보기 전에는
  // 무슨 일이 벌어지는지 알 수 없는 상태를 막는다.
  const previewNext = nextOccurrence(form.date, form.repeatsYearly, new Date())
  const previewN = occurrenceNumber(
    previewNext,
    form.baseYear.trim() === '' ? null : Number(form.baseYear),
    form.repeatsYearly,
  )
  const previewTitle = applyOccurrenceToken(form.title, previewN)
  const tokenUsed = form.title.includes('{n}')
```

- [ ] **Step 4: 기준 연도 입력과 미리보기를 화면에 넣는다**

"매년 반복" 체크박스 바로 아래에 넣는다.

```tsx
          {form.repeatsYearly && (
            <label className="field">
              기준 연도
              <input
                type="number"
                value={form.baseYear}
                placeholder="예: 2024"
                onChange={(e) => setForm({ ...form, baseYear: e.target.value })}
              />
              <span className="hint-text">
                제목에 {'{n}'}을 쓰면 이 연도부터 센 회차가 들어갑니다.
              </span>
            </label>
          )}
          {tokenUsed && (
            <p className={previewN === null ? 'error-text' : 'hint-text'}>
              {previewN === null
                ? '기준 연도가 없거나 다음 발생 연도보다 늦어 회차가 표시되지 않습니다: ' + previewTitle
                : '미리보기: ' + previewTitle}
            </p>
          )}
```

`.hint-text`는 [리사이즈 계획](2026-07-27-admin-upload-auto-resize.md)의 Task 5에서 `App.css`에 추가된다. 그 계획을 먼저 실행하지 않았다면 여기서 추가한다.

```css
.hint-text {
  font-size: 0.8rem;
  opacity: 0.7;
}
```

- [ ] **Step 5: 목록의 날짜도 다음 발생일로 보여준다**

`DDaysPage.tsx`의 `daysUntil` 함수를 지우고 `nextOccurrence`로 대체한다. 목록에서 `daysUntil(dday.date, dday.repeatsYearly)`를 쓰던 자리를 바꾼다.

```ts
              const next = nextOccurrence(dday.date, dday.repeatsYearly, new Date())
              const midnight = new Date()
              midnight.setHours(0, 0, 0, 0)
              const remaining = next === null
                ? null
                : Math.round((next.getTime() - midnight.getTime()) / 86400000)
```

`ddayLabel(remaining)`은 그대로 쓴다. 목록에 날짜 문자열을 그리는 곳이 있으면 `dday.date` 대신 `next`를 포맷한다.

- [ ] **Step 6: 린트, 테스트, 빌드**

Run: `npm --prefix admin run lint && npm --prefix admin run test && npm --prefix admin run build`
Expected: 전부 통과

- [ ] **Step 7: 커밋**

```bash
git add admin/src/ddays/DDaysPage.tsx admin/src/App.css
git commit -m "feat: D-Day 폼에 기준 연도와 회차 미리보기를 넣는다"
```

---

### Task 6: 수동 검증

**Files:** 없음 (확인만)

**Interfaces:**
- Consumes: Task 1~5 전부
- Produces: 없음

- [ ] **Step 1: 관리자 웹에서 기존 D-Day가 멀쩡한지 본다 (회귀 방지)**

`npm --prefix admin run dev`로 띄우고 D-Day 목록을 연다.

확인할 것:
- 기존 두 건이 그대로 뜬다 (`baseYear`가 없어도 깨지지 않는다)
- "미야의 생일!"의 날짜가 이제 **2027.02.10**으로 뜬다 (예전에는 지난 2026.02.10)

- [ ] **Step 2: 토큰을 쓰는 D-Day를 만든다**

제목 `미야의 {n}주년 기념일!`, 날짜 아무 미래 날짜, 매년 반복 켬, 기준 연도 `2024`.

확인할 것:
- 기준 연도 입력이 "매년 반복"을 켰을 때만 나타난다
- 미리보기에 `미야의 2주년 기념일!`이 뜬다 (다음 발생 연도가 2026일 때)
- 기준 연도를 지우면 경고 문구로 바뀐다

- [ ] **Step 3: 앱에서 확인**

```bash
./gradlew :app:installDebug
```

확인할 것:
- 홈 화면 D-Day 카드에 회차가 채워진 제목이 뜬다
- 매년 반복 일정의 날짜가 다음 발생일로 뜬다
- 토큰을 쓰지 않는 기존 D-Day는 예전과 똑같이 보인다

- [ ] **Step 4: 배포**

```bash
npm --prefix admin run build
firebase deploy --only hosting
```

앱은 별도 빌드가 필요하다.
