package com.kellinreaver.rubricislam.domain.usecase

import com.kellinreaver.rubricislam.domain.model.PrayerTime
import com.kellinreaver.rubricislam.domain.repository.PrayerTimeRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class GetPrayerTimesUseCaseTest {

    private val repository: PrayerTimeRepository = mockk()
    private val useCase = GetPrayerTimesUseCase(repository)

    @Test
    fun `invoke returns prayer times from repository for given coordinates`() = runTest {
        val lat = 21.4225
        val lon = 39.8262
        val expected = listOf(
            PrayerTime("Fajr", "04:35"),
            PrayerTime("Dhuhr", "12:10", isNext = true)
        )
        every { repository.getPrayerTimes(lat, lon) } returns flowOf(expected)

        val result = useCase(lat, lon).first()

        assertEquals(expected, result)
        verify(exactly = 1) { repository.getPrayerTimes(lat, lon) }
    }

    @Test
    fun `invoke returns empty list when repository emits none`() = runTest {
        every { repository.getPrayerTimes(any(), any()) } returns flowOf(emptyList())

        val result = useCase(0.0, 0.0).first()

        assertEquals(emptyList<PrayerTime>(), result)
    }

    @Test
    fun `invoke forwards every emitted update from the repository flow`() = runTest {
        val first = listOf(PrayerTime("Fajr", "04:35"))
        val second = listOf(PrayerTime("Fajr", "04:40"))
        every { repository.getPrayerTimes(any(), any()) } returns flowOf(first, second)

        val result = useCase(1.0, 2.0).toList()

        assertEquals(listOf(first, second), result)
    }
}
