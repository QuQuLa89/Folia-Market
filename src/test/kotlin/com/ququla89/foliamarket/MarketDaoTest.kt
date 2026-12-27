package com.ququla89.foliamarket

import com.ququla89.foliamarket.database.DatabaseManager
import com.ququla89.foliamarket.database.MarketDao
import com.ququla89.foliamarket.database.model.MarketItem
import com.ququla89.foliamarket.database.model.MarketItemStatus
import com.ququla89.foliamarket.database.model.MarketSortMode
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`
import java.io.File
import java.util.UUID
import java.util.logging.Logger

class MarketDaoTest {
    @TempDir
    lateinit var tempDir: File

    private lateinit var databaseManager: DatabaseManager
    private lateinit var dao: MarketDao
    private val logger = Logger.getLogger("MarketDaoTest")

    @BeforeEach
    fun setUp() {
        databaseManager = DatabaseManager(tempDir, poolSize = 5, connectionTimeoutMs = 5000L, logger = logger)
        dao = MarketDao(databaseManager)
    }

    @AfterEach
    fun tearDown() {
        databaseManager.close()
    }

    @Test
    fun testInsertAndRetrieveItemWithItemName() {
        val sellerUuid = UUID.randomUUID()
        val item =
            MarketItem(
                sellerUuid = sellerUuid,
                sellerName = "Alice",
                itemName = "Netherite Sword",
                itemBytes = byteArrayOf(10, 20, 30),
                price = 1500.0,
                listedAt = 1000000L,
                expiresAt = 2000000L,
                status = MarketItemStatus.ACTIVE,
            )

        val id = dao.insertItem(item)
        assertTrue(id > 0, "Generated ID must be positive")

        val retrieved = dao.getItemById(id)
        assertNotNull(retrieved)
        assertEquals("Netherite Sword", retrieved?.itemName)
        assertEquals("Alice", retrieved?.sellerName)
        assertEquals(1500.0, retrieved?.price)
        assertEquals(sellerUuid, retrieved?.sellerUuid)
    }

    @Test
    fun testSortModeOrdering() {
        val now = System.currentTimeMillis()
        val future = now + 1000000L

        // Insert 3 items with distinct price, listedAt, and expiresAt
        val item1 =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "PlayerA",
                itemName = "Item Cheap Old ExpiryFar",
                itemBytes = byteArrayOf(1),
                price = 10.0,
                listedAt = now - 3000,
                expiresAt = future + 3000,
                status = MarketItemStatus.ACTIVE,
            )
        val item2 =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "PlayerB",
                itemName = "Item Medium Middle ExpiryClose",
                itemBytes = byteArrayOf(2),
                price = 50.0,
                listedAt = now - 2000,
                expiresAt = future + 1000,
                status = MarketItemStatus.ACTIVE,
            )
        val item3 =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "PlayerC",
                itemName = "Item Expensive New ExpiryMid",
                itemBytes = byteArrayOf(3),
                price = 100.0,
                listedAt = now - 1000,
                expiresAt = future + 2000,
                status = MarketItemStatus.ACTIVE,
            )

        val id1 = dao.insertItem(item1)
        val id2 = dao.insertItem(item2)
        val id3 = dao.insertItem(item3)

        // Test NEWEST sort: item3 (newest listed) -> item2 -> item1
        val newestItems = dao.getActiveItems(0, 10, MarketSortMode.NEWEST)
        assertEquals(listOf(id3, id2, id1), newestItems.map { it.id })

        // Test PRICE_ASC sort: item1 (10.0) -> item2 (50.0) -> item3 (100.0)
        val priceAscItems = dao.getActiveItems(0, 10, MarketSortMode.PRICE_ASC)
        assertEquals(listOf(id1, id2, id3), priceAscItems.map { it.id })

        // Test PRICE_DESC sort: item3 (100.0) -> item2 (50.0) -> item1 (10.0)
        val priceDescItems = dao.getActiveItems(0, 10, MarketSortMode.PRICE_DESC)
        assertEquals(listOf(id3, id2, id1), priceDescItems.map { it.id })

        // Test EXPIRING_SOON sort: item2 (expires first) -> item3 -> item1
        val expiringItems = dao.getActiveItems(0, 10, MarketSortMode.EXPIRING_SOON)
        assertEquals(listOf(id2, id3, id1), expiringItems.map { it.id })
    }

    @Test
    fun testSearchByItemNameAndSellerName() {
        val now = System.currentTimeMillis()
        val future = now + 1000000L

        val swordItem =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "BobTheBuilder",
                itemName = "Diamond Pickaxe",
                itemBytes = byteArrayOf(1),
                price = 200.0,
                listedAt = now,
                expiresAt = future,
                status = MarketItemStatus.ACTIVE,
            )
        val potionItem =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "AlchemistAlice",
                itemName = "Speed Potion",
                itemBytes = byteArrayOf(2),
                price = 50.0,
                listedAt = now,
                expiresAt = future,
                status = MarketItemStatus.ACTIVE,
            )

        dao.insertItem(swordItem)
        dao.insertItem(potionItem)

        // Search matching item name
        val searchByName = dao.getActiveItems(0, 10, MarketSortMode.NEWEST, searchKeyword = "Pickaxe")
        assertEquals(1, searchByName.size)
        assertEquals("Diamond Pickaxe", searchByName[0].itemName)
        assertEquals(1, dao.countActiveItems(searchKeyword = "Pickaxe"))

        // Search matching seller name
        val searchBySeller = dao.getActiveItems(0, 10, MarketSortMode.NEWEST, searchKeyword = "Alchemist")
        assertEquals(1, searchBySeller.size)
        assertEquals("Speed Potion", searchBySeller[0].itemName)
        assertEquals("AlchemistAlice", searchBySeller[0].sellerName)
        assertEquals(1, dao.countActiveItems(searchKeyword = "Alchemist"))

        // Search matching none
        val searchNone = dao.getActiveItems(0, 10, MarketSortMode.NEWEST, searchKeyword = "NonExistent")
        assertEquals(0, searchNone.size)
        assertEquals(0, dao.countActiveItems(searchKeyword = "NonExistent"))

        // Total count without keyword
        assertEquals(2, dao.countActiveItems(searchKeyword = null))
    }

    @Test
    fun testSortModeCycleNext() {
        var mode = MarketSortMode.NEWEST
        mode = mode.next()
        assertEquals(MarketSortMode.PRICE_ASC, mode)
        mode = mode.next()
        assertEquals(MarketSortMode.PRICE_DESC, mode)
        mode = mode.next()
        assertEquals(MarketSortMode.EXPIRING_SOON, mode)
        mode = mode.next()
        assertEquals(MarketSortMode.NEWEST, mode)
    }

    @Test
    fun testSearchByJapaneseKeywords() {
        val now = System.currentTimeMillis()
        val future = now + 1000000L

        val diamondSword =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "Steve",
                itemName = "ダイヤモンドの剣 DIAMOND_SWORD DIAMOND SWORD diamond sword",
                itemBytes = byteArrayOf(1),
                price = 500.0,
                listedAt = now,
                expiresAt = future,
                status = MarketItemStatus.ACTIVE,
            )
        val stonePickaxe =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "Alex",
                itemName = "丸石のツルハシ COBBLESTONE_PICKAXE cobblestone pickaxe",
                itemBytes = byteArrayOf(2),
                price = 30.0,
                listedAt = now,
                expiresAt = future,
                status = MarketItemStatus.ACTIVE,
            )

        dao.insertItem(diamondSword)
        dao.insertItem(stonePickaxe)

        // Search by Japanese kanji / katakana
        val searchByDia = dao.getActiveItems(0, 10, searchKeyword = "ダイヤ")
        assertEquals(1, searchByDia.size)
        assertTrue(searchByDia[0].itemName.contains("ダイヤモンドの剣"))

        val searchBySword = dao.getActiveItems(0, 10, searchKeyword = "剣")
        assertEquals(1, searchBySword.size)
        assertEquals("Steve", searchBySword[0].sellerName)

        val searchByTsuruhashi = dao.getActiveItems(0, 10, searchKeyword = "ツルハシ")
        assertEquals(1, searchByTsuruhashi.size)
        assertEquals("Alex", searchByTsuruhashi[0].sellerName)

        // Search by English material keywords
        val searchByEnglish = dao.getActiveItems(0, 10, searchKeyword = "diamond")
        assertEquals(1, searchByEnglish.size)

        // Search not matching
        val searchNotFound = dao.getActiveItems(0, 10, searchKeyword = "ネザライト")
        assertEquals(0, searchNotFound.size)
    }

    @Test
    fun testUpdateItemName() {
        val now = System.currentTimeMillis()
        val item =
            MarketItem(
                sellerUuid = UUID.randomUUID(),
                sellerName = "Trader",
                itemName = "old_name",
                itemBytes = byteArrayOf(1),
                price = 100.0,
                listedAt = now,
                expiresAt = now + 100000L,
                status = MarketItemStatus.ACTIVE,
            )
        val id = dao.insertItem(item)
        val updated = dao.updateItemName(id, "ダイヤモンドの剣 DIAMOND_SWORD diamond sword")
        assertTrue(updated)

        val retrieved = dao.getItemById(id)
        assertNotNull(retrieved)
        assertEquals("ダイヤモンドの剣 DIAMOND_SWORD diamond sword", retrieved?.itemName)
    }

    @Test
    fun testGetItemsBySellerPaginationAndCount() {
        val sellerA = UUID.randomUUID()
        val sellerB = UUID.randomUUID()
        val now = System.currentTimeMillis()
        val future = now + 100000L

        val ids =
            (1..5).map { idx ->
                dao.insertItem(
                    MarketItem(
                        sellerUuid = sellerA,
                        sellerName = "SellerA",
                        itemName = "Item $idx",
                        itemBytes = byteArrayOf(idx.toByte()),
                        price = idx * 10.0,
                        listedAt = now + idx * 1000L,
                        expiresAt = future,
                        status = if (idx <= 3) MarketItemStatus.ACTIVE else MarketItemStatus.SOLD,
                    ),
                )
            }

        dao.insertItem(
            MarketItem(
                sellerUuid = sellerB,
                sellerName = "SellerB",
                itemName = "Other Seller Item",
                itemBytes = byteArrayOf(99),
                price = 999.0,
                listedAt = now + 9000L,
                expiresAt = future,
                status = MarketItemStatus.ACTIVE,
            ),
        )

        assertEquals(5, dao.countItemsBySeller(sellerA))
        assertEquals(3, dao.countItemsBySeller(sellerA, MarketItemStatus.ACTIVE))
        assertEquals(2, dao.countItemsBySeller(sellerA, MarketItemStatus.SOLD))

        // Ordered by listed_at DESC: ids[4], ids[3], ids[2], ids[1], ids[0]
        val page0 = dao.getItemsBySeller(sellerA, offset = 0, limit = 2)
        assertEquals(listOf(ids[4], ids[3]), page0.map { it.id })

        val page1 = dao.getItemsBySeller(sellerA, offset = 2, limit = 2)
        assertEquals(listOf(ids[2], ids[1]), page1.map { it.id })

        val page2 = dao.getItemsBySeller(sellerA, offset = 4, limit = 2)
        assertEquals(listOf(ids[0]), page2.map { it.id })

        val activeOnly = dao.getItemsBySeller(sellerA, status = MarketItemStatus.ACTIVE, offset = 0, limit = 2)
        assertEquals(listOf(ids[2], ids[1]), activeOnly.map { it.id })
    }

    @Test
    fun testBackfillSearchIndexesProcessesOnlyUnindexedRowsInBatches() {
        val now = System.currentTimeMillis()
        val future = now + 100000L
        val seller = UUID.randomUUID()

        val idUnindexed1 =
            dao.insertItem(
                MarketItem(
                    sellerUuid = seller,
                    sellerName = "Steve",
                    itemName = "",
                    itemBytes = byteArrayOf(1),
                    price = 10.0,
                    listedAt = now,
                    expiresAt = future,
                    status = MarketItemStatus.ACTIVE,
                ),
            )
        val idIndexed =
            dao.insertItem(
                MarketItem(
                    sellerUuid = seller,
                    sellerName = "Steve",
                    itemName = "Already Indexed",
                    itemBytes = byteArrayOf(2),
                    price = 20.0,
                    listedAt = now,
                    expiresAt = future,
                    status = MarketItemStatus.ACTIVE,
                ),
            )
        val idUnindexed2 =
            dao.insertItem(
                MarketItem(
                    sellerUuid = seller,
                    sellerName = "Steve",
                    itemName = "   ",
                    itemBytes = byteArrayOf(3),
                    price = 30.0,
                    listedAt = now,
                    expiresAt = future,
                    status = MarketItemStatus.ACTIVE,
                ),
            )
        val idUnindexed3 =
            dao.insertItem(
                MarketItem(
                    sellerUuid = seller,
                    sellerName = "Steve",
                    itemName = "",
                    itemBytes = byteArrayOf(4),
                    price = 40.0,
                    listedAt = now,
                    expiresAt = future,
                    status = MarketItemStatus.ACTIVE,
                ),
            )

        val mockStack = mock(ItemStack::class.java)
        `when`(mockStack.type).thenReturn(Material.DIAMOND_SWORD)
        `when`(mockStack.hasItemMeta()).thenReturn(false)

        mockStatic(ItemStack::class.java).use { items ->
            items.`when`<ItemStack> { ItemStack.deserializeBytes(byteArrayOf(1)) }.thenReturn(mockStack)
            items.`when`<ItemStack> { ItemStack.deserializeBytes(byteArrayOf(3)) }.thenReturn(mockStack)
            items.`when`<ItemStack> { ItemStack.deserializeBytes(byteArrayOf(4)) }.thenReturn(mockStack)

            val updatedCount = dao.backfillSearchIndexes(logger, batchSize = 2)
            assertEquals(3, updatedCount)

            assertTrue(dao.getItemById(idUnindexed1)?.itemName?.contains("DIAMOND_SWORD") == true)
            assertTrue(dao.getItemById(idUnindexed2)?.itemName?.contains("DIAMOND_SWORD") == true)
            assertTrue(dao.getItemById(idUnindexed3)?.itemName?.contains("DIAMOND_SWORD") == true)
            assertEquals("Already Indexed", dao.getItemById(idIndexed)?.itemName)

            // Running again should skip all already-indexed items
            assertEquals(0, dao.backfillSearchIndexes(logger, batchSize = 2))
        }
    }

    @Test
    fun testDeleteItem() {
        val now = System.currentTimeMillis()
        val id =
            dao.insertItem(
                MarketItem(
                    sellerUuid = UUID.randomUUID(),
                    sellerName = "TempSeller",
                    itemName = "Temp Item",
                    itemBytes = byteArrayOf(5),
                    price = 50.0,
                    listedAt = now,
                    expiresAt = now + 10000L,
                    status = MarketItemStatus.ACTIVE,
                ),
            )

        assertTrue(dao.deleteItem(id))
        assertNull(dao.getItemById(id))
        assertFalse(dao.deleteItem(id))
    }
}
