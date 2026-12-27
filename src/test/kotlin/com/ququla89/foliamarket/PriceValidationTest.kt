package com.ququla89.foliamarket

import com.ququla89.foliamarket.command.MarketCommand
import com.ququla89.foliamarket.database.MarketDao
import com.ququla89.foliamarket.economy.EconomyService
import com.ququla89.foliamarket.engine.MarketService
import com.ququla89.foliamarket.engine.StressTestService
import com.ququla89.foliamarket.gui.MarketGui
import com.ququla89.foliamarket.scheduler.SchedulerAdapter
import org.bukkit.command.Command
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PriceValidationTest {
    private val logger = Logger.getLogger("PriceValidationTest")

    @Test
    fun `market sell command rejects NaN and infinite prices before invoking MarketService`() {
        val plugin = mock(Plugin::class.java)
        val marketService = mock(MarketService::class.java)
        val stressTestService = mock(StressTestService::class.java)
        val marketDao = mock(MarketDao::class.java)
        val marketGui = mock(MarketGui::class.java)
        val command = mock(Command::class.java)
        val player = mock(Player::class.java)

        `when`(player.hasPermission("foliamarket.sell")).thenReturn(true)
        `when`(marketService.minPrice).thenReturn(1.0)
        `when`(marketService.maxPrice).thenReturn(1000000.0)

        val executor =
            MarketCommand(
                plugin = plugin,
                marketService = marketService,
                stressTestService = stressTestService,
                marketDao = marketDao,
                marketGui = marketGui,
                config = YamlConfiguration(),
                reloadCallback = {},
            )

        for (rawPrice in listOf("NaN", "Infinity", "-Infinity", "0", "-10")) {
            val handled = executor.onCommand(player, command, "market", arrayOf("sell", rawPrice))
            assertTrue(handled)
        }

        verify(marketService, never()).listItem(
            org.mockito.ArgumentMatchers.any(Player::class.java) ?: player,
            org.mockito.ArgumentMatchers.anyDouble(),
        )
    }

    @Test
    fun `MarketService listItem rejects NaN and infinite prices without touching inventory or database`() {
        val dao = mock(MarketDao::class.java)
        val economy = mock(EconomyService::class.java)
        val scheduler = mock(SchedulerAdapter::class.java)
        val player = mock(Player::class.java)

        `when`(economy.isAvailable()).thenReturn(true)

        val market = MarketService(dao, economy, scheduler, YamlConfiguration(), logger)

        for (invalidPrice in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFalse(market.listItem(player, invalidPrice).join())
        }

        verify(player, never()).getInventory()
        verifyNoInteractions(dao, scheduler)
    }
}
