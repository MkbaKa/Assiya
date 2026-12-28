package github.mkbaka.assiya.platform.bukkit.internal.equipment

import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot.HEAD
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot.MAIN_HAND
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot.OFF_HAND
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EquipmentWindowTest {

    private val id = UUID.randomUUID()
    private val entity = Proxy.newProxyInstance(Entity::class.java.classLoader, arrayOf(Entity::class.java)) { _, method, _ ->
        check(method.name == "getUniqueId")
        id
    } as Entity
    private val session = AssiyaSession(entity)

    @AfterTest
    fun clear() {
        EquipmentWindows.cancel(id)
    }

    @Test
    fun laterChangesKeepTheFirstTimerAndReplaceOnlyTheReceipt() {
        session.dirtyEquipmentSlots.clear()
        val first = window(MAIN_HAND)
        val original = first.result
        val second = window(OFF_HAND)
        val third = window(MAIN_HAND)
        assertTrue(EquipmentWindows.schedule(first, 8L))
        assertFalse(EquipmentWindows.schedule(second, 8L))
        assertFalse(EquipmentWindows.schedule(third, 8L))
        assertTrue(first.task.isActive)
        assertTrue(original.isCancelled)
        assertTrue(second.result.isCancelled)
        assertSame(third.result, first.result)
        assertEquals(setOf(MAIN_HAND, OFF_HAND), first.slotsToRead())
    }

    @Test
    fun joinReadDoesNotInheritAnOrdinaryDelay() {
        session.dirtyEquipmentSlots.clear()
        val waiting = window(HEAD)
        val initial = window(*BukkitEquipmentSlot.entries.toTypedArray())
        assertTrue(EquipmentWindows.schedule(waiting, 8L))
        assertTrue(EquipmentWindows.schedule(initial, 0L))
        assertTrue(waiting.task.isCancelled)
        EquipmentWindows.finish(waiting)
        assertEquals(BukkitEquipmentSlot.entries.toSet(), initial.slotsToRead())
        EquipmentWindows.cancel(id)
        assertTrue(initial.task.isCancelled)
    }

    @Test
    fun sameSlotChangedWhileReadingSurvivesThePreviousCacheUpdate() = runBlocking {
        val first = window(MAIN_HAND)
        assertTrue(EquipmentWindows.schedule(first, 8L))
        EquipmentWindows.beginRead(first)
        val slots = first.slotsToRead()
        assertEquals(BukkitEquipmentSlot.entries.toSet(), slots)

        val next = window(MAIN_HAND)
        assertTrue(EquipmentWindows.schedule(next, 8L))
        val reading = launch(start = CoroutineStart.UNDISPATCHED) { EquipmentWindows.beginRead(next) }
        assertFalse(reading.isCompleted)
        session.dirtyEquipmentSlots.removeAll(slots)
        first.task.cancel()
        reading.join()
        EquipmentWindows.finish(first)
        assertEquals(setOf(MAIN_HAND), next.slotsToRead())
        EquipmentWindows.cancel(id)
        assertTrue(next.task.isCancelled)
        EquipmentWindows.finish(next)
    }

    @Test
    fun failedReadsStayDirtyUntilARefreshSucceeds() {
        session.dirtyEquipmentSlots.clear()
        val failed = window(HEAD)
        failed.slotsToRead()
        assertEquals(setOf(HEAD, OFF_HAND), window(OFF_HAND).slotsToRead())
    }

    private fun window(vararg slots: BukkitEquipmentSlot) = EquipmentWindow(session, Job(), slots, CompletableFuture())
}
