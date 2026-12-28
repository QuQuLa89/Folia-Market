package com.ququla89.foliamarket

import com.ququla89.foliamarket.database.MarketDao
import com.ququla89.foliamarket.economy.EconomyService
import com.ququla89.foliamarket.engine.MarketService
import com.ququla89.foliamarket.scheduler.SchedulerAdapter
import org.bukkit.configuration.file.YamlConfiguration
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ConfigClampAndReloadTest {
    private val logger = Logger.getLogger("ConfigClampAndReloadTest")

    @Test
    fun `MarketService clamps out of range and non finite numeric settings on init and reload`() {
        val dao = mock(MarketDao::class.java)
        val economy = mock(EconomyService::class.java)
        val scheduler = mock(SchedulerAdapter::class.java)

        val lowConfig =
            YamlConfiguration().apply {
                set("economy.tax-percent", -25.0)
                set("economy.min-price", -10.0)
                set("economy.max-price", 0.0)
                set("market.listing-duration-hours", -5L)
                set("market.max-listings-per-player", 0)
            }

        val service = MarketService(dao, economy, scheduler, lowConfig, logger)
        assertEquals(0.0, service.taxPercent)
        assertEquals(0.01, service.minPrice)
        assertEquals(0.01, service.maxPrice)
        assertEquals(1L, service.durationHours)
        assertEquals(1, service.maxListingsPerPlayer)

        val highConfig =
            YamlConfiguration().apply {
                set("economy.tax-percent", 180.0)
                set("economy.min-price", 500.0)
                set("economy.max-price", 100.0)
                set("market.listing-duration-hours", 99_999L)
                set("market.max-listings-per-player", 50_000)
            }

        service.reloadConfig(highConfig)
        assertEquals(100.0, service.taxPercent)
        assertEquals(500.0, service.minPrice)
        assertEquals(500.0, service.maxPrice)
        assertEquals(8_760L, service.durationHours)
        assertEquals(1_000, service.maxListingsPerPlayer)

        val nonFiniteConfig =
            YamlConfiguration().apply {
                set("economy.tax-percent", Double.NaN)
                set("economy.min-price", Double.POSITIVE_INFINITY)
                set("economy.max-price", Double.NEGATIVE_INFINITY)
                set("market.listing-duration-hours", 48L)
                set("market.max-listings-per-player", 25)
            }

        service.reloadConfig(nonFiniteConfig)
        assertEquals(5.0, service.taxPercent)
        assertEquals(1.0, service.minPrice)
        assertEquals(1_000_000.0, service.maxPrice)
        assertEquals(48L, service.durationHours)
        assertEquals(25, service.maxListingsPerPlayer)
    }

    @Test
    fun `rescheduleGuiRefreshTask cancels previous handle and schedules updated interval`() {
        val scheduler = mock(SchedulerAdapter::class.java)
        val previousHandle = mock(AutoCloseable::class.java)
        val newHandle = mock(AutoCloseable::class.java)
        val action = Runnable {}

        `when`(scheduler.runTimerAsync(200L, 200L, action)).thenReturn(newHandle)

        val result =
            FoliaMarketPlugin.rescheduleGuiRefreshTask(
                currentHandle = previousHandle,
                refreshIntervalSeconds = 10L,
                scheduler = scheduler,
                refreshAction = action,
            )

        verify(previousHandle).close()
        verify(scheduler).runTimerAsync(200L, 200L, action)
        assertSame(newHandle, result)
    }

    @Test
    fun `rescheduleGuiRefreshTask cancels previous handle and skips scheduling when disabled`() {
        val scheduler = mock(SchedulerAdapter::class.java)
        val previousHandle = mock(AutoCloseable::class.java)
        val action = Runnable {}

        val result =
            FoliaMarketPlugin.rescheduleGuiRefreshTask(
                currentHandle = previousHandle,
                refreshIntervalSeconds = 0L,
                scheduler = scheduler,
                refreshAction = action,
            )

        verify(previousHandle).close()
        verify(scheduler, never()).runTimerAsync(
            anyLong(),
            anyLong(),
            any(Runnable::class.java) ?: action,
        )
        assertNull(result)
    }

    @Test
    fun `rescheduleGuiRefreshTask clamps excessively large refresh interval`() {
        val scheduler = mock(SchedulerAdapter::class.java)
        val newHandle = mock(AutoCloseable::class.java)
        val action = Runnable {}
        val expectedTicks = FoliaMarketPlugin.MAX_GUI_REFRESH_INTERVAL_SECONDS * 20L

        `when`(scheduler.runTimerAsync(expectedTicks, expectedTicks, action)).thenReturn(newHandle)

        val result =
            FoliaMarketPlugin.rescheduleGuiRefreshTask(
                currentHandle = null,
                refreshIntervalSeconds = Long.MAX_VALUE,
                scheduler = scheduler,
                refreshAction = action,
            )

        verify(scheduler).runTimerAsync(expectedTicks, expectedTicks, action)
        assertSame(newHandle, result)
    }
}
