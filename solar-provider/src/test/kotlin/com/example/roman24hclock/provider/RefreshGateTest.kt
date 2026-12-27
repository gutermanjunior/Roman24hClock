package com.example.roman24hclock.provider

import org.junit.Test

class RefreshGateTest {
    @Test fun orderAndCooldown() = GateChecks().orderAndCooldown()
    @Test fun autoFirstAndTimeout() = GateChecks().autoFirstAndTimeout()
    @Test fun simultaneousOwners() = GateChecks().simultaneousOwners()
    @Test fun boundary() = GateChecks().boundary()
}
