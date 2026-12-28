package me.onvo.domain.account

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import me.onvo.core.format.OnvoCountry

/** The picker and the wire both use UTC calendar days, including across time-zone changes. */
class BirthDates(now: Instant = Clock.System.now()) {
    private val last = now.toLocalDateTime(TimeZone.UTC).date.minus(13, DateTimeUnit.YEAR)
    val days = LocalDate(1900, 1, 1).milliseconds()..last.milliseconds()
    val years = 1900..last.year

    fun parse(value: String?): Long? = value?.let {
        runCatching { LocalDate.parse(it).milliseconds() }.getOrNull()?.takeIf(days::contains)
    }

    private fun LocalDate.milliseconds() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}

data class PersonalDetails(
    val date: Long?,
    val gender: String?,
    val country: String?,
    val showCountry: Boolean,
    val showGender: Boolean,
) {
    constructor(user: AccountDetails, dates: BirthDates) : this(
        dates.parse(user.birthDate),
        user.gender?.takeIf { it == "male" || it == "female" },
        user.country?.uppercase(),
        user.showCountry,
        user.showGender,
    )

    fun update(dates: BirthDates): ProfileUpdate? {
        if (gender != "male" && gender != "female") return null
        if (country == null || country !in OnvoCountry.byCode || date == null || date !in dates.days) return null
        return ProfileUpdate(
            birthDate = Instant.fromEpochMilliseconds(date).toLocalDateTime(TimeZone.UTC).date.toString(),
            gender = gender,
            country = country,
            showGender = showGender,
            showCountry = showCountry,
        )
    }
}
