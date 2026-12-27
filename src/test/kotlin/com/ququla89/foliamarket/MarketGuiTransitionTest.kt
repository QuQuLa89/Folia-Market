package com.ququla89.foliamarket

import com.ququla89.foliamarket.database.MarketDao
import com.ququla89.foliamarket.database.model.MarketItem
import com.ququla89.foliamarket.database.model.MarketItemStatus
import com.ququla89.foliamarket.database.model.MarketSortMode
import com.ququla89.foliamarket.economy.EconomyService
import com.ququla89.foliamarket.engine.MarketService
import com.ququla89.foliamarket.gui.GuiListener
import com.ququla89.foliamarket.gui.GuiType
import com.ququla89.foliamarket.gui.MarketGui
import com.ququla89.foliamarket.gui.MarketHolder
import com.ququla89.foliamarket.scheduler.SchedulerAdapter
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.ArgumentMatchers.isNull
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID
import java.util.function.Consumer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class MarketGuiTransitionTest {
    @Test
    fun `opening market preserves new slot state after the old market holder closes`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val playerId = UUID.randomUUID()
        val player = mock(Player::class.java)
        `when`(player.uniqueId).thenReturn(playerId)
        val oldInventory = mock(Inventory::class.java)
        `when`(oldInventory.holder).thenReturn(MarketHolder(GuiType.MY_LISTINGS))
        val newInventory = mock(Inventory::class.java)
        val view = mock(InventoryView::class.java)
        `when`(view.topInventory).thenReturn(oldInventory)
        `when`(player.openInventory).thenReturn(view)
        val scheduler = mock(SchedulerAdapter::class.java)
        doAnswer {
            it.getArgument<Runnable>(0).run()
            null
        }.`when`(scheduler)
            .runAsync(any(Runnable::class.java) ?: Runnable {})
        doAnswer {
            it.getArgument<Runnable>(2).run()
            null
        }.`when`(scheduler)
            .runAtEntity(any(Entity::class.java) ?: player, isNull(), any(Runnable::class.java) ?: Runnable {})
        val dao = mock(MarketDao::class.java)
        val item =
            MarketItem(
                id = 42L,
                sellerUuid = UUID.randomUUID(),
                sellerName = "QuQuLa89",
                itemBytes = byteArrayOf(1),
                price = 100.0,
                listedAt = 1L,
                expiresAt = Long.MAX_VALUE,
                status = MarketItemStatus.ACTIVE,
            )
        `when`(dao.countActiveItems(null)).thenReturn(1)
        `when`(dao.getActiveItems(0, MarketGui.PAGE_SIZE, MarketSortMode.NEWEST, null)).thenReturn(listOf(item))
        val economy = mock(EconomyService::class.java)
        `when`(economy.getCurrencyName()).thenReturn("円")
        val gui = MarketGui(plugin, dao, economy, scheduler, YamlConfiguration())
        val listener = GuiListener(gui, mock(MarketService::class.java))
        val close = mock(InventoryCloseEvent::class.java)
        `when`(close.inventory).thenReturn(oldInventory)
        `when`(close.player).thenReturn(player)
        doAnswer {
            listener.onInventoryClose(close)
            `when`(view.topInventory).thenReturn(newInventory)
            view
        }.`when`(player).openInventory(newInventory)
        val stack = mock(ItemStack::class.java)
        `when`(stack.clone()).thenReturn(stack)

        mockStatic(Bukkit::class.java).use { bukkit ->
            mockStatic(ItemStack::class.java).use { items ->
                mockConstruction(ItemStack::class.java).use {
                    items.`when`<ItemStack> { ItemStack.deserializeBytes(item.itemBytes) }.thenReturn(stack)
                    bukkit
                        .`when`<Inventory> {
                            Bukkit.createInventory(any(InventoryHolder::class.java), eq(54), any(Component::class.java))
                        }.thenAnswer {
                            `when`(newInventory.holder).thenReturn(it.getArgument(0))
                            newInventory
                        }
                    gui.openMarket(player)
                    val field = MarketGui::class.java.getDeclaredField("playerSlotState").apply { isAccessible = true }
                    val state = field.get(gui) as Map<*, *>
                    assertEquals(mapOf(0 to 42L), state[playerId])
                    gui.openMarket(player)
                    verify(player, times(1)).openInventory(newInventory)
                    verify(newInventory, times(1)).setItem(0, stack)
                    assertEquals(mapOf(0 to 42L), state[playerId])
                }
            }
        }
    }

    @Test
    fun `openMarket cleans up playerSlotState when openInventory returns null`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val playerId = UUID.randomUUID()
        val player = mock(Player::class.java)
        `when`(player.uniqueId).thenReturn(playerId)
        val oldInventory = mock(Inventory::class.java)
        val newInventory = mock(Inventory::class.java)
        val view = mock(InventoryView::class.java)
        `when`(view.topInventory).thenReturn(oldInventory)
        `when`(player.openInventory).thenReturn(view)
        `when`(player.openInventory(newInventory)).thenReturn(null)
        val scheduler = mock(SchedulerAdapter::class.java)
        doAnswer {
            it.getArgument<Runnable>(0).run()
            null
        }.`when`(scheduler)
            .runAsync(any(Runnable::class.java) ?: Runnable {})
        doAnswer {
            it.getArgument<Runnable>(2).run()
            null
        }.`when`(scheduler)
            .runAtEntity(any(Entity::class.java) ?: player, isNull(), any(Runnable::class.java) ?: Runnable {})
        val dao = mock(MarketDao::class.java)
        `when`(dao.countActiveItems(null)).thenReturn(0)
        `when`(dao.getActiveItems(0, MarketGui.PAGE_SIZE, MarketSortMode.NEWEST, null)).thenReturn(emptyList())
        val economy = mock(EconomyService::class.java)
        val gui = MarketGui(plugin, dao, economy, scheduler, YamlConfiguration())

        mockStatic(Bukkit::class.java).use { bukkit ->
            bukkit
                .`when`<Inventory> {
                    Bukkit.createInventory(any(InventoryHolder::class.java), eq(54), any(Component::class.java))
                }.thenReturn(newInventory)

            gui.openMarket(player)

            val field = MarketGui::class.java.getDeclaredField("playerSlotState").apply { isAccessible = true }
            val state = field.get(gui) as Map<*, *>
            assertNull(state[playerId])
        }
    }

    @Test
    fun `onPlayerQuit removes playerSlotState entry`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val playerId = UUID.randomUUID()
        val player = mock(Player::class.java)
        `when`(player.uniqueId).thenReturn(playerId)
        val gui =
            MarketGui(
                plugin,
                mock(MarketDao::class.java),
                mock(EconomyService::class.java),
                mock(SchedulerAdapter::class.java),
                YamlConfiguration(),
            )
        val listener = GuiListener(gui, mock(MarketService::class.java))

        val field = MarketGui::class.java.getDeclaredField("playerSlotState").apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        val state = field.get(gui) as MutableMap<UUID, MutableMap<Int, Long>>
        state[playerId] = mutableMapOf(0 to 99L)

        val quitEvent = mock(PlayerQuitEvent::class.java)
        `when`(quitEvent.player).thenReturn(player)
        listener.onPlayerQuit(quitEvent)

        assertFalse(state.containsKey(playerId))
    }

    @Test
    fun `onInventoryClick cancels COLLECT_TO_CURSOR and MOVE_TO_OTHER_INVENTORY from bottom inventory`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val gui =
            MarketGui(
                plugin,
                mock(MarketDao::class.java),
                mock(EconomyService::class.java),
                mock(SchedulerAdapter::class.java),
                YamlConfiguration(),
            )
        val listener = GuiListener(gui, mock(MarketService::class.java))
        val player = mock(Player::class.java)
        `when`(player.uniqueId).thenReturn(UUID.randomUUID())
        val topInventory = mock(Inventory::class.java)
        `when`(topInventory.holder).thenReturn(MarketHolder(GuiType.MARKET))
        `when`(topInventory.size).thenReturn(54)

        for (blockedAction in listOf(InventoryAction.COLLECT_TO_CURSOR, InventoryAction.MOVE_TO_OTHER_INVENTORY)) {
            val event = mock(InventoryClickEvent::class.java)
            `when`(event.inventory).thenReturn(topInventory)
            `when`(event.whoClicked).thenReturn(player)
            `when`(event.rawSlot).thenReturn(60)
            `when`(event.isShiftClick).thenReturn(false)
            `when`(event.action).thenReturn(blockedAction)

            listener.onInventoryClick(event)

            verify(event).isCancelled = true
        }
    }

    @Test
    fun `createFillerPane attaches folia_market_filler PDC key`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val gui =
            MarketGui(
                plugin,
                mock(MarketDao::class.java),
                mock(EconomyService::class.java),
                mock(SchedulerAdapter::class.java),
                YamlConfiguration(),
            )
        val meta = mock(ItemMeta::class.java)
        val pdc = mock(PersistentDataContainer::class.java)
        `when`(meta.persistentDataContainer).thenReturn(pdc)

        mockConstruction(ItemStack::class.java) { mockStack, _ ->
            doAnswer { invocation ->
                @Suppress("UNCHECKED_CAST")
                val consumer = invocation.getArgument<Consumer<ItemMeta>>(0)
                consumer.accept(meta)
                true
            }.`when`(mockStack).editMeta(any<Consumer<ItemMeta>>())
        }.use {
            gui.createFillerPane()
            verify(pdc).set(gui.fillerKey, PersistentDataType.BYTE, 1.toByte())
        }
    }

    @Test
    fun `openMyListings queries seller listings with SQL pagination`() {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.name).thenReturn("FoliaMarket")
        val playerId = UUID.randomUUID()
        val player = mock(Player::class.java)
        `when`(player.uniqueId).thenReturn(playerId)
        val inventory = mock(Inventory::class.java)
        val scheduler = mock(SchedulerAdapter::class.java)
        doAnswer {
            it.getArgument<Runnable>(0).run()
            null
        }.`when`(scheduler)
            .runAsync(any(Runnable::class.java) ?: Runnable {})
        doAnswer {
            it.getArgument<Runnable>(2).run()
            null
        }.`when`(scheduler)
            .runAtEntity(any(Entity::class.java) ?: player, isNull(), any(Runnable::class.java) ?: Runnable {})
        val dao = mock(MarketDao::class.java)
        `when`(dao.countItemsBySeller(playerId)).thenReturn(90)
        `when`(dao.getItemsBySeller(playerId, null, MarketGui.PAGE_SIZE, MarketGui.PAGE_SIZE)).thenReturn(emptyList())
        val economy = mock(EconomyService::class.java)
        `when`(economy.getCurrencyName()).thenReturn("円")
        val gui = MarketGui(plugin, dao, economy, scheduler, YamlConfiguration())

        mockStatic(Bukkit::class.java).use { bukkit ->
            mockConstruction(ItemStack::class.java).use {
                bukkit
                    .`when`<Inventory> {
                        Bukkit.createInventory(any(InventoryHolder::class.java), eq(54), any(Component::class.java))
                    }.thenReturn(inventory)

                gui.openMyListings(player, page = 1)

                verify(dao).countItemsBySeller(playerId)
                verify(dao).getItemsBySeller(playerId, null, MarketGui.PAGE_SIZE, MarketGui.PAGE_SIZE)
            }
        }
    }
}
