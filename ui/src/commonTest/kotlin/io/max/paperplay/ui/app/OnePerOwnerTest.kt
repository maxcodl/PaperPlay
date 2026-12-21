package io.max.paperplay.ui.app

import io.max.paperplay.ui.logic.OnePerOwner
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class OnePerOwnerTest {
    private class Backend(var alive: Boolean = true)

    @Test
    fun reopeningTheWindowGetsTheSameBackendUntilTheServicesEnd() {
        val one = OnePerOwner<Any, Backend>()
        val services = Any()
        assertNull(one.current { it.alive })
        val first = one.of(services, { it.alive }) { Backend() }
        assertSame(first, one.of(services, { it.alive }) { Backend() })
        assertSame(first, one.current { it.alive })
        // Shut down for a restore: a new one, also for new services.
        first.alive = false
        assertNull(one.current { it.alive })
        val second = one.of(services, { it.alive }) { Backend() }
        assertNotSame(first, second)
        assertNotSame(second, one.of(Any(), { it.alive }) { Backend() })
    }
}
