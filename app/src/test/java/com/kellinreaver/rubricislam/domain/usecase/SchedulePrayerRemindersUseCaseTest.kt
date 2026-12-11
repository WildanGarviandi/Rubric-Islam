package com.kellinreaver.rubricislam.domain.usecase

import com.kellinreaver.rubricislam.domain.model.PrayerReminder
import com.kellinreaver.rubricislam.domain.model.PrayerTime
import com.kellinreaver.rubricislam.domain.repository.ReminderRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SchedulePrayerRemindersUseCaseTest {

    private val reminderRepository: ReminderRepository = mockk(relaxed = true)
    private val useCase = SchedulePrayerRemindersUseCase(reminderRepository)

    private val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Picks a prayer time 15 minutes away from the current clock (future if the current
     * minute is before :30, past otherwise). The margin keeps the today/tomorrow decision
     * stable even though the use case reads the clock again a moment later.
     */
    private fun prayerTimeAwayFromNow(): LocalTime {
        val now = LocalTime.now()
        return if (now.minute < 30) now.plusMinutes(15) else now.minusMinutes(15)
    }

    private fun expectedMillis(prayerTime: LocalTime): Long {
        val parsed = LocalTime.parse(prayerTime.format(formatter), formatter)
        val date = if (!parsed.isBefore(LocalTime.now())) {
            LocalDate.now()
        } else {
            LocalDate.now().plusDays(1)
        }
        return parsed.atDate(date).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    @Test
    fun `schedules alarm for today when prayer time has not passed yet`() = runTest {
        val prayerTime = prayerTimeAwayFromNow().let {
            if (it.isAfter(LocalTime.now())) it else it.plusMinutes(30)
        }
        every { reminderRepository.getPrayerReminders() } returns
            flowOf(listOf(PrayerReminder("Fajr", isEnabled = true)))

        useCase(listOf(PrayerTime("Fajr", prayerTime.format(formatter))))

        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm("Fajr", expectedMillis(prayerTime))
        }
        verify(exactly = 0) { reminderRepository.cancelPrayerAlarm(any()) }
    }

    @Test
    fun `schedules alarm for tomorrow when prayer time has already passed`() = runTest {
        val prayerTime = prayerTimeAwayFromNow().let {
            if (it.isBefore(LocalTime.now())) it else it.minusMinutes(30)
        }
        every { reminderRepository.getPrayerReminders() } returns
            flowOf(listOf(PrayerReminder("Maghrib", isEnabled = true)))

        useCase(listOf(PrayerTime("Maghrib", prayerTime.format(formatter))))

        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm("Maghrib", expectedMillis(prayerTime))
        }
    }

    @Test
    fun `cancels alarm when reminder entry is missing`() = runTest {
        every { reminderRepository.getPrayerReminders() } returns flowOf(emptyList())

        useCase(listOf(PrayerTime("Asr", "15:20")))

        verify(exactly = 1) { reminderRepository.cancelPrayerAlarm("Asr") }
        verify(exactly = 0) { reminderRepository.schedulePrayerAlarm(any(), any()) }
    }

    @Test
    fun `cancels alarm when reminder is disabled`() = runTest {
        every { reminderRepository.getPrayerReminders() } returns
            flowOf(listOf(PrayerReminder("Isha", isEnabled = false)))

        useCase(listOf(PrayerTime("Isha", "21:05")))

        verify(exactly = 1) { reminderRepository.cancelPrayerAlarm("Isha") }
        verify(exactly = 0) { reminderRepository.schedulePrayerAlarm(any(), any()) }
    }

    @Test
    fun `parses time strings with timezone suffixes from the aladhan api`() = runTest {
        every { reminderRepository.getPrayerReminders() } returns
            flowOf(
                listOf(
                    PrayerReminder("Fajr", isEnabled = true),
                    PrayerReminder("Maghrib", isEnabled = true)
                )
            )

        useCase(
            listOf(
                PrayerTime("Fajr", "04:35 (Etc/GMT-3)"),
                PrayerTime("Maghrib", "18:02(GMT+3)")
            )
        )

        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm(
                "Fajr",
                expectedMillis(LocalTime.parse("04:35", formatter))
            )
        }
        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm(
                "Maghrib",
                expectedMillis(LocalTime.parse("18:02", formatter))
            )
        }
    }

    @Test
    fun `schedules each enabled prayer independently and cancels disabled ones`() = runTest {
        val future = prayerTimeAwayFromNow()
        val past = if (future.isAfter(LocalTime.now())) {
            future.minusMinutes(30)
        } else {
            future.plusMinutes(30)
        }
        every { reminderRepository.getPrayerReminders() } returns
            flowOf(
                listOf(
                    PrayerReminder("Fajr", isEnabled = true),
                    PrayerReminder("Dhuhr", isEnabled = false),
                    PrayerReminder("Asr", isEnabled = true),
                    PrayerReminder("Maghrib", isEnabled = true)
                )
            )

        useCase(
            listOf(
                PrayerTime("Fajr", future.format(formatter)),
                PrayerTime("Dhuhr", past.format(formatter)),
                PrayerTime("Asr", future.format(formatter)),
                PrayerTime("Maghrib", past.format(formatter))
            )
        )

        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm("Fajr", expectedMillis(future))
        }
        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm("Asr", expectedMillis(future))
        }
        verify(exactly = 1) {
            reminderRepository.schedulePrayerAlarm("Maghrib", expectedMillis(past))
        }
        verify(exactly = 1) { reminderRepository.cancelPrayerAlarm("Dhuhr") }
        verify(exactly = 0) { reminderRepository.schedulePrayerAlarm("Dhuhr", any()) }
    }
}
