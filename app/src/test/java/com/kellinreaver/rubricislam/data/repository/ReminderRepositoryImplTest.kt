package com.kellinreaver.rubricislam.data.repository

import android.app.AlarmManager
import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// ponytail: pin SDK 34; default resolution lands on an old android-all jar lacking setAlarmClock (API 21+)
@Config(sdk = [34])
@RunWith(RobolectricTestRunner::class)
class ReminderRepositoryImplTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val repository = ReminderRepositoryImpl(context)

    private fun alarmManager(): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    @Test
    fun `all five prayers are enabled by default`() = runTest {
        val reminders = repository.getPrayerReminders().first()

        assertEquals(
            listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"),
            reminders.map { it.prayerName }
        )
        assertTrue(reminders.all { it.isEnabled })
    }

    @Test
    fun `isReminderEnabled defaults to true for unknown prayer`() {
        assertTrue(repository.isReminderEnabled("Fajr"))
    }

    @Test
    fun `toggle off persists and updates flow`() = runTest {
        repository.toggleReminder("Fajr", false)

        assertFalse(repository.isReminderEnabled("Fajr"))
        val fajr = repository.getPrayerReminders().first().single { it.prayerName == "Fajr" }
        assertFalse(fajr.isEnabled)
    }

    @Test
    fun `toggle on re-enables and persists`() = runTest {
        repository.toggleReminder("Asr", false)
        repository.toggleReminder("Asr", true)

        assertTrue(repository.isReminderEnabled("Asr"))
        val asr = repository.getPrayerReminders().first().single { it.prayerName == "Asr" }
        assertTrue(asr.isEnabled)
    }

    @Test
    fun `toggle off cancels scheduled alarm`() = runTest {
        repository.schedulePrayerAlarm("Maghrib", System.currentTimeMillis() + 60_000)
        assertNotNull(shadowOf(alarmManager()).nextScheduledAlarm)

        repository.toggleReminder("Maghrib", false)

        assertNull(shadowOf(alarmManager()).nextScheduledAlarm)
    }

    @Test
    fun `schedulePrayerAlarm registers alarm clock with given trigger time`() {
        val trigger = System.currentTimeMillis() + 3_600_000

        repository.schedulePrayerAlarm("Isha", trigger)

        assertEquals(trigger, shadowOf(alarmManager()).nextScheduledAlarm?.triggerAtMs)
    }

    @Test
    fun `reminders reload from prefs on new instance`() {
        runBlocking { repository.toggleReminder("Dhuhr", false) }

        val reloaded = ReminderRepositoryImpl(context)
        val dhuhr = runBlocking {
            reloaded.getPrayerReminders().first().single { it.prayerName == "Dhuhr" }
        }
        assertFalse(dhuhr.isEnabled)
    }
}
