package dev.porthub.touch

import org.junit.Assert.*
import org.junit.Test

class SdlPadTest {
    private val events = mutableListOf<String>()
    private val pad = object : SdlPad() {
        override fun button(index: Int, down: Boolean) { events += "b$index=$down" }
        override fun axis(index: Int, value: Short) { events += "a$index=$value" }
    }

    @Test fun noPhantomPadOrRepeatedButtonsAndAllInputsReleasedOnPause() {
        pad.release()
        assertTrue(events.isEmpty())
        val held = floatArrayOf(-1f, 0.5f, 1f, 0f, 0f, 1f)
        repeat(2) { pad.update(TouchControl.UP or 1, held) }
        assertEquals(listOf("b0=true", "b11=true", "a0=-32768", "a1=16384", "a2=32767", "a5=32767"), events)
        events.clear()
        repeat(2) { pad.release() }
        assertEquals(listOf("b0=false", "b11=false", "a0=0", "a1=0", "a2=0", "a5=-32768"), events)
    }

    @Test fun remappedTriggerAndSimultaneousButtonReachTheGameIndependently() {
        val p = TouchProfile.presets().single { it.name == "Standard gamepad" }
        val a = p.controls.single { it.bind == "A" }
        a.bind = "L2"
        val b = p.controls.single { it.bind == "B" }
        val engine = TouchEngine(p)
        engine.area(0f, 0f, 1920f, 1080f)
        fun send() = pad.update(engine.buttons(), engine.axes())
        engine.down(0, engine.x(a), engine.y(a))
        engine.down(1, engine.x(b), engine.y(b))
        send()
        engine.up(0)
        send()
        engine.releaseAll()
        send()
        assertEquals(listOf("b1=true", "a4=32767", "a4=-32768", "b1=false"), events)
    }
}
