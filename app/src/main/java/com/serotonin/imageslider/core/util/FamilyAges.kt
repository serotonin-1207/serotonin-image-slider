package com.serotonin.imageslider.core.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 가족 구성원 한 명. [birthDate]는 생년월일이다.
 * [birthdayAlert]를 켜면 생일 3일 전부터 당일까지 사진 위에 미리 알린다.
 */
data class FamilyMember(
    val name: String,
    val birthDate: LocalDate,
    val birthdayAlert: Boolean = false,
    /** 생일이 음력이면 true. 이때 [birthDate]의 월·일은 음력 값이다. */
    val lunarBirthday: Boolean = false,
    /**
     * 「생일 전에만 보이기」. 켜면 평소에는 사진 위에 나오지 않다가
     * 생일 [BIRTHDAY_NOTICE_DAYS]일 전부터 당일까지만 생일 날짜와 그 해 나이를 보여 준다.
     * 선물이나 잔치를 미리 준비하려는 용도라서, 촬영일 기준 나이는 표시하지 않는다.
     */
    val beforeBirthdayOnly: Boolean = false,
)

/**
 * 사진 촬영 시점의 가족 나이를 계산한다.
 *
 * 나이는 한국식 세는 나이를 쓴다. 태어난 해에 한 살이고 해가 바뀌면 한 살을 더한다.
 * 따라서 촬영 연도에서 태어난 연도를 빼고 1을 더하면 된다.
 *
 * 설정에는 `이름|yyyy-MM-dd` 항목을 `;`로 이어 붙인 문자열로 저장한다.
 * 이름에 구분자가 들어가면 인코딩이 깨지므로 저장할 때 걸러낸다.
 */
object FamilyAges {
    private const val ENTRY_SEPARATOR = ";"
    private const val FIELD_SEPARATOR = "|"
    private val dateFormat: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    const val MAX_MEMBERS = 12
    const val MAX_NAME_LENGTH = 12

    /** 이름에서 구분자와 앞뒤 공백을 제거한다. */
    fun sanitizeName(raw: String): String =
        raw.replace(ENTRY_SEPARATOR, "").replace(FIELD_SEPARATOR, "").trim().take(MAX_NAME_LENGTH)

    /**
     * 생일 알림을 켠 사람만 세 번째 칸에 `1`을 붙인다. 예전에 저장한 두 칸짜리도 그대로 읽힌다.
     *
     * 네 번째 칸은 표시 방식 표식을 모아 둔 자리다. `L`은 음력, `B`는 「생일 전에만 보이기」이며
     * 둘 다면 `LB`가 된다. 예전 데이터의 `L` 한 글자도 그대로 음력으로 읽힌다.
     */
    fun encode(members: List<FamilyMember>): String =
        members.take(MAX_MEMBERS)
            .filter { it.name.isNotBlank() }
            .joinToString(ENTRY_SEPARATOR) { member ->
                val base = "${member.name}$FIELD_SEPARATOR${member.birthDate.format(dateFormat)}"
                val flags = buildString {
                    if (member.lunarBirthday) append('L')
                    if (member.beforeBirthdayOnly) append('B')
                }
                when {
                    flags.isNotEmpty() -> "$base$FIELD_SEPARATOR${if (member.birthdayAlert) 1 else 0}$FIELD_SEPARATOR$flags"
                    member.birthdayAlert -> "$base${FIELD_SEPARATOR}1"
                    else -> base
                }
            }

    fun decode(raw: String): List<FamilyMember> =
        raw.split(ENTRY_SEPARATOR)
            .asSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() }
            .mapNotNull { entry ->
                val fields = entry.split(FIELD_SEPARATOR)
                if (fields.size < 2) return@mapNotNull null
                val name = fields[0].trim()
                val date = runCatching { LocalDate.parse(fields[1].trim(), dateFormat) }.getOrNull()
                val alert = fields.getOrNull(2)?.trim() == "1"
                val flags = fields.getOrNull(3)?.trim()?.uppercase().orEmpty()
                if (name.isEmpty() || date == null) null
                else FamilyMember(name, date, alert, flags.contains('L'), flags.contains('B'))
            }
            .take(MAX_MEMBERS)
            .toList()

    /**
     * [photoDate] 시점의 한국식 세는 나이.
     * 아직 태어나기 전이면 null 을 돌려주어 표시하지 않는다.
     */
    fun koreanAgeAt(member: FamilyMember, photoDate: LocalDate): Int? {
        if (photoDate.isBefore(member.birthDate)) return null
        return photoDate.year - member.birthDate.year + 1
    }

    /**
     * 촬영일 기준 나이 목록을 만든다.
     * 실제 출생 후 2년 미만은 "이름 102일", 그 이후는 기존 세는나이인 "이름 12살"로 표시한다.
     * 태어나기 전인 사람은 빠진다.
     *
     * 「생일 전에만 보이기」를 켠 사람은 여기에 나오지 않는다. 그 사람은 [birthdayCountdowns] 가 맡는다.
     */
    fun describeAges(members: List<FamilyMember>, photoDate: LocalDate): List<String> =
        members.filterNot(FamilyMember::beforeBirthdayOnly).mapNotNull { member ->
            koreanAgeAt(member, photoDate)?.let { age ->
                val ageText = if (photoDate.isBefore(member.birthDate.plusYears(2))) {
                    val days = ChronoUnit.DAYS.between(member.birthDate, photoDate) + 1
                    "${days}일"
                } else {
                    "${age}살"
                }
                "${member.name} $ageText"
            }
        }

    /**
     * 오늘이 생일인 사람의 이름. 음력 생일이면 그 해 양력 날짜와 비교한다.
     * 「생일 전에만 보이기」를 켠 사람은 [birthdayCountdowns] 가 당일 문구까지 내므로 여기서 뺀다.
     */
    fun birthdayNames(members: List<FamilyMember>, date: LocalDate): List<String> =
        members.filterNot(FamilyMember::beforeBirthdayOnly)
            .filter { birthdayInYear(it, date.year) == date }
            .map(FamilyMember::name)

    /** 생일을 미리 보여 주는 기간. 30일 전부터 당일까지다. */
    const val BIRTHDAY_NOTICE_DAYS = 30

    /**
     * [today] 기준으로 생일이 며칠 남았는지. 알림을 켠 사람만 대상이다.
     * 3일 전 ~ 당일이면 남은 일수(0이면 당일), 그 밖이면 null 이다.
     * 생일이 지나면 곧바로 사라진다.
     */
    fun daysUntilBirthday(member: FamilyMember, today: LocalDate): Int? {
        if (!member.birthdayAlert) return null
        val next = nextBirthday(member, today) ?: return null
        val remaining = ChronoUnit.DAYS.between(today, next).toInt()
        return if (remaining in 0..BIRTHDAY_NOTICE_DAYS) remaining else null
    }

    /**
     * [year]년에 이 사람의 생일이 양력으로 며칠인지.
     * 음력 생일이면 그 해의 양력 날짜로 바꿔서 돌려준다.
     */
    fun birthdayInYear(member: FamilyMember, year: Int): LocalDate? =
        if (member.lunarBirthday) {
            KoreanLunar.solarDateOf(member.birthDate.monthValue, member.birthDate.dayOfMonth, year)
        } else {
            runCatching { member.birthDate.withYear(year) }.getOrNull()
        }

    /** [today] 이후로 가장 가까운 생일(양력). 올해가 지났으면 내년을 본다. */
    fun nextBirthday(member: FamilyMember, today: LocalDate): LocalDate? =
        listOf(today.year, today.year + 1)
            .mapNotNull { birthdayInYear(member, it) }
            .firstOrNull { !it.isBefore(today) }

    /**
     * 사진 위에 띄울 생일 예고 문구. 알림을 켠 사람만 나온다.
     * 「생일 전에만 보이기」를 켠 사람은 [birthdayCountdowns] 가 맡으므로 여기서 뺀다.
     */
    fun birthdayNotices(members: List<FamilyMember>, today: LocalDate): List<String> =
        members.filterNot(FamilyMember::beforeBirthdayOnly).mapNotNull { member ->
            daysUntilBirthday(member, today)?.let { remaining ->
                val label = if (member.lunarBirthday) "${member.name}(음력)" else member.name
                if (remaining == 0) "🎂 D-DAY  오늘은 ${label}의 생일입니다"
                else "🎈 D-$remaining  ${label}의 생일"
            }
        }

    /**
     * 「생일 전에만 보이기」를 켠 사람의 예고 문구.
     * 생일 [BIRTHDAY_NOTICE_DAYS]일 전부터 당일까지만 나오고 생일이 지나면 사라진다.
     *
     * 이 문구의 나이는 **촬영일이 아니라 생일이 드는 해의 나이**다.
     * 다른 사람은 사진을 찍은 날의 나이가 나오므로 헷갈리지 않도록 `올해 12살`처럼 연도를 밝힌다.
     * 연말에 다음 해 생일이 잡히면 `2027년 12살`로 적어 올해가 아님을 드러낸다.
     *
     * 음력 생일이면 [nextBirthday] 가 그 해 양력 날짜로 바꿔 주므로 잔치를 미리 준비할 수 있다.
     */
    fun birthdayCountdowns(members: List<FamilyMember>, today: LocalDate): List<String> =
        members.filter(FamilyMember::beforeBirthdayOnly).mapNotNull { member ->
            val next = nextBirthday(member, today) ?: return@mapNotNull null
            val remaining = ChronoUnit.DAYS.between(today, next).toInt()
            if (remaining !in 0..BIRTHDAY_NOTICE_DAYS) return@mapNotNull null
            val label = if (member.lunarBirthday) "${member.name}(음력)" else member.name
            val age = next.year - member.birthDate.year + 1
            val ageText = if (next.year == today.year) "올해 ${age}살" else "${next.year}년 ${age}살"
            if (remaining == 0) "🎂 D-DAY  오늘은 ${label}의 생일입니다 · $ageText"
            else "🎁 D-$remaining  ${label} 생일 ${next.monthValue}월 ${next.dayOfMonth}일 · $ageText"
        }
}
