package com.thedonmoose.farra

import android.app.Application
import com.thedonmoose.farra.onboarding.FakeDevice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FarraRuntimeTest {

    private val device = FakeDevice()
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() = device.install()

    @After
    fun tearDown() = FarraRuntime.resetForTest()

    @Test
    fun bothScreensShareOneBackend() {
        val top = FarraRuntime.acquire(app)
        val bottom = FarraRuntime.acquire(app)

        assertSame(top, bottom)
        assertEquals(1, device.controllersCreated)
    }

    @Test
    fun closingOneScreenKeepsTheBackendForTheOther() {
        val top = FarraRuntime.acquire(app)
        FarraRuntime.acquire(app)

        top.release()

        assertSame(top, FarraRuntime.acquire(app))
    }

    @Test
    fun aNewBackendIsBuiltAfterTheLastScreenCloses() {
        val first = FarraRuntime.acquire(app)
        first.release()

        assertNotSame(first, FarraRuntime.acquire(app))
    }

    @Test
    fun aNewBackendIsBuiltAfterQuit() {
        val first = FarraRuntime.acquire(app)

        first.quit {}

        assertNotSame(first, FarraRuntime.acquire(app))
    }
}
