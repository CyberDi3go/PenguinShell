package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «ip a» abría «Buses Municipales» («ipa» dentro de «municipales»). */
class R2RoutingTest {
    private val apps = listOf(App("Buses Municipales", "es.buses.municipales"), App("PS App", "x.ps"))

 // Como en la app: isApp = una única coincidencia (también «contiene»); isExactApp = nombre exacto.
    private fun ctx(guest: Set<String> = emptySet()) = LineRouter.Context(
        isLauncherCommand = { false },
        hasGuestCommand = { it in guest },
        isApp = { n -> (AppMatcher.resolve(n, apps) as? AppMatcher.Match.One) != null },
        linux = LineRouter.Linux.INSTALLED,
        isExactApp = { n -> (AppMatcher.resolve(n, apps) as? AppMatcher.Match.One)?.app?.let { AppMatcher.isExactLabel(n, it.label) } == true },
    )

    @Test fun causaIpaDentroDeMunicipales() {
        assertEquals(AppMatcher.Match.One(apps[0]), AppMatcher.resolve("ip a", apps))
    }

    @Test fun comandosConArgumentosVanALinux() {
        for (guest in listOf(emptySet(), setOf("ip", "ls"))) {
            for (t in listOf("ip a", "ip addr", "ls -la")) {
                assertEquals("$t guest=$guest", LineRouter.Target.LINUX, LineRouter.decide(t, ctx(guest)).target)
            }
        }
    }

    @Test fun nombreExactoDeAppLaAbre() {
        assertEquals(LineRouter.Route(LineRouter.Target.APP, "open buses municipales"), LineRouter.decide("buses municipales", ctx()))
        assertEquals(LineRouter.Route(LineRouter.Target.APP, "open PS App"), LineRouter.decide("PS App", ctx(setOf("ps"))))
    }

    @Test fun prefijosExplicitosSiguenForzandoLinux() {
        assertEquals(LineRouter.Route(LineRouter.Target.LINUX, "ip a"), LineRouter.decide("!ip a", ctx()))
        assertEquals(LineRouter.Route(LineRouter.Target.LINUX, "buses municipales"), LineRouter.decide("linux buses municipales", ctx()))
    }

    @Test fun avisoNetlinkUnaVezPorSesion() {
        assertFalse(NetlinkHint.shouldShow(listOf("total 4", "drwxr-xr-x")))
        assertTrue(NetlinkHint.shouldShow(listOf("Cannot bind netlink socket: Permission denied")))
        assertFalse(NetlinkHint.shouldShow(listOf("Cannot bind netlink socket: Permission denied")))
    }
}
