package sh.rdp.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.MoneyFormatting
import sh.rdp.android.data.model.Server
import sh.rdp.android.ui.DetailRoute

class ModelAndFormattingTest {

    @Test
    fun serverStatusFlagAndWindowsDetection() {
        val nl = Server(
            id = "1",
            hostname = "edge-01.acme.dev",
            node = "NL-AMS-03",
            distro = "Ubuntu 24.04",
            status = "running",
            ipAddress = "185.242.76.14",
            planName = "Linux-10-1C-1M",
            vcpu = 1,
            ramMb = 1024,
            diskGb = 10,
            monthlyPriceEur = "3.60"
        )
        val darwinLinux = Server(
            id = "2",
            hostname = "darwin-01.acme.dev",
            node = "DE-FRA-01",
            distro = "Debian 12 Bookworm",
            status = "stopped",
            ipAddress = "185.242.76.29"
        )
        val twinLinux = Server(
            id = "3",
            hostname = "twin-db.acme.dev",
            node = "NL-AMS-01",
            distro = "Ubuntu 24.04",
            status = "running",
            ipAddress = "185.242.76.30"
        )
        val win = Server(
            id = "4",
            hostname = "build-runner",
            node = "US-NYC-02",
            distro = "Windows Server 2025",
            status = "installing",
            ipAddress = "91.208.184.77"
        )

        assertTrue(nl.isRunning)
        assertFalse(nl.isStopped)
        assertFalse(nl.isWindows)
        assertEquals("edge-01", nl.shortHostname)
        assertEquals("\uD83C\uDDF3\uD83C\uDDF1", nl.countryFlag)
        assertEquals("Amsterdam, Netherlands", nl.formattedLocation)
        assertEquals("Linux-10-1C-1M · 1 vCPU · 1 GB · 10 GB NVMe · €3.60/mo", nl.formattedPlanSummary)

        // Hostnames containing "win" must NOT be misclassified as Windows when distro is Linux
        assertTrue(darwinLinux.isStopped)
        assertFalse(darwinLinux.isWindows)
        assertFalse(twinLinux.isWindows)
        assertEquals("\uD83C\uDDE9\uD83C\uDDEA", darwinLinux.countryFlag)

        assertTrue(win.isInstalling)
        assertTrue(win.isWindows)
        assertEquals("\uD83C\uDDFA\uD83C\uDDF8", win.countryFlag)
    }

    @Test
    fun serverToStringRedactsPassword() {
        val withSecret = Server(
            id = "42",
            hostname = "secret-box.acme.dev",
            node = "NL-AMS-01",
            status = "running",
            password = "SuperSecretPassword!99"
        )
        val rendered = withSecret.toString()
        assertFalse("Password leaked in toString(): $rendered", rendered.contains("SuperSecretPassword!99"))
        assertTrue("Expected redacted marker in toString(): $rendered", rendered.contains("password=***"))

        val withoutSecret = withSecret.copy(password = null)
        assertTrue(withoutSecret.toString().contains("password=null"))
    }

    @Test
    fun moneyFormattingFromCentsHandlesDecimalsNegativesAndInvalid() {
        assertEquals("4.48", MoneyFormatting.fromCents("448"))
        assertEquals("43.00", MoneyFormatting.fromCents("4300"))
        assertEquals("0.00", MoneyFormatting.fromCents("0"))
        assertEquals("0.00", MoneyFormatting.fromCents("-0"))
        assertEquals("2.50", MoneyFormatting.fromCents("250.0"))
        assertEquals("-2.50", MoneyFormatting.fromCents("-250"))
        assertEquals("43.00", MoneyFormatting.fromCents("€4300"))
        assertNull(MoneyFormatting.fromCents(""))
        assertNull(MoneyFormatting.fromCents("   "))
        assertNull(MoneyFormatting.fromCents("abc"))
        assertNull(MoneyFormatting.fromCents(null))
    }

    @Test
    fun moneyFormattingFromEurHandlesWholeEurosThousandsAndNegatives() {
        assertEquals("100.00", MoneyFormatting.fromEur("100"))
        assertEquals("142.50", MoneyFormatting.fromEur("142.50"))
        assertEquals("3.60", MoneyFormatting.fromEur("€3.60"))
        assertEquals("1234.50", MoneyFormatting.fromEur("1,234.50"))
        assertEquals("1234.50", MoneyFormatting.fromEur("1.234,50"))
        assertEquals("1000.00", MoneyFormatting.fromEur("1,000"))
        assertEquals("1250.00", MoneyFormatting.fromEur("1\u00A0250.00"))
        assertEquals("-12.50", MoneyFormatting.fromEur("-12.50"))
        assertEquals("3.60", MoneyFormatting.fromEur("3,60"))
        assertNull(MoneyFormatting.fromEur("not-a-number"))
        assertNull(MoneyFormatting.fromEur(""))
        assertNull(MoneyFormatting.fromEur(null))
    }

    @Test
    fun moneyFormattingFormatCurrencyAndBackwardCompat() {
        assertEquals("€142.50", MoneyFormatting.formatCurrency("142.50", "EUR"))
        assertEquals("-€12.50", MoneyFormatting.formatCurrency("-12.50", "EUR"))
        assertEquals("€3.60/mo", MoneyFormatting.formatCurrency("3.60", "EUR", "/mo"))
        assertEquals("$19.99", MoneyFormatting.formatCurrency("19.99", "USD"))
        assertEquals("£9.50", MoneyFormatting.formatCurrency("9.50", "GBP"))
        assertEquals("15.00 CHF", MoneyFormatting.formatCurrency("15.00", "CHF"))
        assertEquals("€0.00", MoneyFormatting.formatCurrency(null, "EUR"))

        // Legacy helper compatibility
        assertEquals("4.48", MoneyFormatting.formatEurAmount("448"))
        assertEquals("43.00", MoneyFormatting.formatEurAmount("4300"))
        assertEquals("0.00", MoneyFormatting.formatEurAmount("0"))
        assertEquals("142.50", MoneyFormatting.formatEurAmount("142.50"))
        assertEquals("3.60", MoneyFormatting.formatEurAmount("€3.60"))
        assertEquals("2.50", MoneyFormatting.formatEurAmount("250"))
        assertEquals("100.00", MoneyFormatting.formatEurAmount("100", assumeCentsIfInteger = false))
    }

    @Test
    fun formatBytesScalesUnits() {
        assertEquals("0 B", MoneyFormatting.formatBytes(0))
        assertEquals("512 B", MoneyFormatting.formatBytes(512))
        assertEquals("2.5 KB", MoneyFormatting.formatBytes(2560))
        assertEquals("1.5 MB", MoneyFormatting.formatBytes(1_572_864))
        assertEquals("2.25 GB", MoneyFormatting.formatBytes(2_415_919_104L))
    }

    @Test
    fun dateFormattingSupportsIsoOffsetSqlAndDateOnly() {
        // Midday UTC avoids date rollover across all IANA timezones (-12..+14)
        val iso = DateFormatting.formatDate("2026-11-20T12:00:00Z")
        assertTrue("Expected 20. Nov 2026 in $iso", iso.contains("Nov 2026"))

        val offset = DateFormatting.formatDate("2026-11-20T14:30:00+02:00")
        assertTrue("Expected Nov 2026 in $offset", offset.contains("Nov 2026"))

        val sql = DateFormatting.formatDateTime("2026-11-20 12:30:00")
        assertTrue("Expected Nov in SQL formatted timestamp: $sql", sql.contains("Nov") && sql.contains("at"))

        val dateOnly = DateFormatting.formatDate("2026-11-20")
        assertTrue("Expected Nov 2026 in $dateOnly", dateOnly.contains("Nov 2026"))

        assertEquals("—", DateFormatting.formatDate(""))
        assertEquals("—", DateFormatting.formatDate(null))
        assertEquals("—", DateFormatting.formatDateTime(""))
    }

    @Test
    fun detailRouteEncodeDecodeRoundTrip() {
        val routes = listOf(
            DetailRoute.Server("4821"),
            DetailRoute.ServerBackups("4821"),
            DetailRoute.ServerFirewall("4821"),
            DetailRoute.Domain("acme.dev"),
            DetailRoute.Ticket("18420")
        )
        routes.forEach { route ->
            val encoded = route.encode()
            assertEquals(route, DetailRoute.decode(encoded))
        }

        assertNull(DetailRoute.decode(""))
        assertNull(DetailRoute.decode("server:"))
        assertNull(DetailRoute.decode(":4821"))
        assertNull(DetailRoute.decode("unknown:4821"))
        assertNull(DetailRoute.decode("server"))
    }
}
