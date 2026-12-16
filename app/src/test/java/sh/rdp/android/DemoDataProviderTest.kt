package sh.rdp.android

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sh.rdp.android.data.api.RdpApiException
import sh.rdp.android.data.model.FirewallRule
import sh.rdp.android.data.repository.DemoDataProvider

class DemoDataProviderTest {

    @Test
    fun unknownResourceIdsThrow404InsteadOfFallingBack() = runBlocking {
        val demo = DemoDataProvider()

        try {
            demo.getServer("nonexistent-server-id")
            fail("Expected RdpApiException(404) for unknown server ID")
        } catch (e: RdpApiException) {
            assertEquals(404, e.statusCode)
        }

        try {
            demo.getDomain("unknown-domain.example")
            fail("Expected RdpApiException(404) for unknown domain ID")
        } catch (e: RdpApiException) {
            assertEquals(404, e.statusCode)
        }

        try {
            demo.getTicket("999999")
            fail("Expected RdpApiException(404) for unknown ticket ID")
        } catch (e: RdpApiException) {
            assertEquals(404, e.statusCode)
        }
    }

    @Test
    fun resetServerPasswordPersistsAcrossReadsAndResetRestoresInitialState() = runBlocking {
        val demo = DemoDataProvider()
        val initial = demo.getServer("4821")
        val initialPassword = initial.password

        val generated = demo.resetServerPassword("4821")
        assertNotEquals(initialPassword, generated)

        val refreshed = demo.getServer("4821")
        assertEquals(generated, refreshed.password)

        // Mutate server status & reset demo state
        demo.powerServer("4821", "stop")
        assertEquals("stopped", demo.getServer("4821").status)

        demo.reset()
        val afterReset = demo.getServer("4821")
        assertEquals("running", afterReset.status)
        assertEquals(initialPassword, afterReset.password)
    }

    @Test
    fun backupSlotsAddAndRemoveUpdateTotalsAndClampRetention() = runBlocking {
        val demo = DemoDataProvider()
        val initial = demo.getBackups("4821")
        val added = demo.addBackupSlot("4821")
        assertEquals(initial.paidSlots + 1, added.paidSlots)
        assertEquals(initial.totalSlots + 1, added.totalSlots)

        val scheduled = demo.updateBackupSchedule("4821", hourUtc = 4, retention = added.totalSlots)
        assertEquals(added.totalSlots, scheduled.retention)

        val removed = demo.removeBackupSlot("4821")
        assertEquals(initial.paidSlots, removed.paidSlots)
        assertEquals(initial.totalSlots, removed.totalSlots)
        assertTrue("Retention must not exceed totalSlots", removed.retention <= removed.totalSlots)
    }

    @Test
    fun concurrentFirewallRuleCreationIsThreadSafe() = runBlocking {
        val demo = DemoDataProvider()
        val initialCount = demo.getFirewall("4821").rules.size

        (1..6).map { i ->
            async {
                demo.createFirewallRule(
                    "4821",
                    FirewallRule(
                        pos = 0,
                        type = "in",
                        action = "ACCEPT",
                        proto = "tcp",
                        dport = (8000 + i).toString(),
                        comment = "Rule $i"
                    )
                )
            }
        }.awaitAll()

        val after = demo.getFirewall("4821")
        assertEquals(initialCount + 6, after.rules.size)
        assertEquals(after.rules.size, after.rules.map { it.pos }.distinct().size)
    }
}
