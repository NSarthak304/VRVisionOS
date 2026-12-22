package com.nexus.xr

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class XrTest {
    private fun near(a: Vec3, b: Vec3) = assertTrue("$a != $b", (a - b).length < 1e-3f)
    private val forward = Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
    private fun ray(yaw: Float, pitch: Float) = Ray(Vec3(0f, 0f, 0f), direction(yaw, pitch))

    private class Recorder : InteractionListener {
        val touches = mutableListOf<TouchAction>(); val closed = mutableListOf<Int>()
        override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) { touches += action }
        override fun onClosed(windowId: Int) { closed += windowId }
    }

    @Test fun quaternionRotation() {
        near(Vec3(0f, 0f, -1f), Quat.axisAngle(Vec3(0f, 1f, 0f), (PI / 2).toFloat()).rotate(Vec3(1f, 0f, 0f)))
    }

    @Test fun uprightLandscapePhoneLooksForward() {
        // Display 90: top of the phone to the left, screen facing the user who looks north.
        // Device axes in the Android world: x = up (+Z), y = west (-X), z = south (-Y).
        // That is the rotation matrix with columns (0,0,1), (-1,0,0), (0,-1,0).
        val device = Quat(0.5f, 0.5f, -0.5f, 0.5f)
        near(Vec3(0f, 0f, 1f), device.rotate(Vec3(1f, 0f, 0f)))
        near(Vec3(-1f, 0f, 0f), device.rotate(Vec3(0f, 1f, 0f)))
        val camera = cameraOrientation(device, 90)
        near(Vec3(0f, 0f, -1f), camera.rotate(Vec3(0f, 0f, -1f)))
        near(Vec3(0f, 1f, 0f), camera.rotate(Vec3(0f, 1f, 0f)))
        near(Vec3(1f, 0f, 0f), camera.rotate(Vec3(1f, 0f, 0f)))
    }

    @Test fun otherLandscapeAlsoUpright() {
        // Device axes: x = down, y = east, z = south.
        val device = Quat(0.5f, 0.5f, 0.5f, -0.5f)
        near(Vec3(0f, 0f, -1f), device.rotate(Vec3(1f, 0f, 0f)))
        near(Vec3(1f, 0f, 0f), device.rotate(Vec3(0f, 1f, 0f)))
        val camera = cameraOrientation(device, 270)
        near(Vec3(0f, 0f, -1f), camera.rotate(Vec3(0f, 0f, -1f)))
        near(Vec3(0f, 1f, 0f), camera.rotate(Vec3(0f, 1f, 0f)))
    }

    @Test fun recenterMakesHeadingForward() {
        val turned = Quat.axisAngle(Vec3(0f, 1f, 0f), -1.2f)
        assertEquals(1.2f, yawOf(turned), 1e-3f)
        assertEquals(0f, yawOf(recentered(turned, yawOf(turned))), 1e-3f)
    }

    @Test fun viewportRayAndCrop() {
        near(Vec3(0f, 0f, -1f), viewportRay(Quat.IDENTITY, 0.5f, 0.5f, 60f, 2f).direction)
        assertTrue(viewportRay(Quat.IDENTITY, 1f, 0f, 60f, 2f).direction.let { it.x > 0 && it.y > 0 })
        assertEquals(Pair(0.5f, 0.5f), coverMap(0.5f, 0.5f, 1.33f, 2f))
        assertTrue(coverMap(0.5f, 0f, 1.33f, 2f).second < 0f)
    }

    @Test fun hitRegions() {
        val w = SpatialWindow(1, AppType.NOTES, 0f, 0f, 2f, 1f, 0.6f)
        fun at(x: Float, y: Float) = hitTest(Ray(Vec3(0f, 0f, 0f), Vec3(x, y, -2f).normalized()), w)?.region
        assertEquals(Region.CONTENT, at(0f, 0f))
        assertEquals(Region.TITLE, at(-0.3f, 0.33f))
        for (c in controlLayout(w)) assertEquals(c.region, at(c.x, c.y))
        assertNull(at(0.7f, 0f))
        assertNull(hitTest(Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f)), w))
        val topLeft = hitTest(Ray(Vec3(0f, 0f, 0f), Vec3(-0.49f, 0.29f, -2f).normalized()), w)!!
        assertTrue(topLeft.u < 0.05f && topLeft.v < 0.05f)
    }

    @Test fun nearestWindowWinsAndSingleInstance() {
        val m = WindowManager()
        val a = m.open(AppType.NOTES, 0f)
        val b = m.open(AppType.CLOCK, 0f)
        m.replace(b.copy(yaw = 0f, distance = 1.2f))
        m.focus(a.id)
        assertEquals(b.id, m.pick(ray(0f, 0.02f))!!.windowId)
        assertEquals(a.id, m.open(AppType.NOTES, 0f).id)
        assertEquals(2, m.windows.size)
        m.minimize(b.id)
        assertEquals(a.id, m.pick(ray(0f, 0.02f))!!.windowId)
    }

    @Test fun windowLimitEvicts() {
        val m = WindowManager(maxWindows = 2)
        val home = m.open(AppType.HOME, 0f); val notes = m.open(AppType.NOTES, 0f)
        val gone = mutableListOf<Int>()
        m.open(AppType.CLOCK, 0f) { gone += it }
        assertEquals(listOf(notes.id), gone); assertNotNull(m.get(home.id))
    }

    @Test fun contentTouchSequenceAndCancel() {
        val m = WindowManager(); val r = Recorder(); val c = InteractionController(m, r)
        m.open(AppType.NOTES, 0f)
        c.handle(1, PointerPhase.DOWN, ray(0f, 0.02f)); c.handle(1, PointerPhase.MOVE, ray(0.05f, 0f)); c.handle(1, PointerPhase.UP, ray(0.05f, 0f))
        c.handle(1, PointerPhase.DOWN, ray(0f, 0.02f)); c.cancelAll()
        assertEquals(listOf(TouchAction.DOWN, TouchAction.MOVE, TouchAction.UP, TouchAction.DOWN, TouchAction.CANCEL), r.touches)
    }

    @Test fun contentDraggedOutIsADropNotATap() {
        val m = WindowManager()
        val events = mutableListOf<String>()
        val c = InteractionController(m, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) { events += action.name }
            override fun onClosed(windowId: Int) {}
            override fun onDragOutside(windowId: Int) { events += "outside" }
            override fun onDraggedOut(windowId: Int, ray: Ray) { events += "dropped" }
        })
        val win = m.open(AppType.NOTES, 0f)
        c.handle(1, PointerPhase.DOWN, ray(0f, 0.02f))
        c.handle(1, PointerPhase.MOVE, ray(1.0f, 0f))
        c.handle(1, PointerPhase.MOVE, ray(1.1f, 0f))
        c.handle(1, PointerPhase.UP, ray(1.1f, 0f))
        assertEquals(listOf("DOWN", "outside", "MOVE", "MOVE", "CANCEL", "dropped"), events)
        // Coming back inside before letting go is an ordinary release.
        events.clear()
        c.handle(1, PointerPhase.DOWN, ray(0f, 0.02f))
        c.handle(1, PointerPhase.MOVE, ray(1.0f, 0f))
        c.handle(1, PointerPhase.MOVE, ray(0.02f, 0f))
        c.handle(1, PointerPhase.UP, ray(0.02f, 0f))
        assertEquals(listOf("DOWN", "outside", "MOVE", "MOVE", "UP"), events)
        assertNotNull(m.get(win.id))
    }

    @Test fun dragMovesAndTwoHandsScale() {
        val m = WindowManager(); val c = InteractionController(m, Recorder())
        val w = m.open(AppType.NOTES, 0f)
        val bar = Ray(Vec3(0f, 0f, 0f), w.point(-0.2f, w.h / 2 + 0.03f).normalized())
        c.handle(1, PointerPhase.DOWN, bar)
        c.handle(1, PointerPhase.MOVE, Ray(bar.origin, Quat.axisAngle(Vec3(0f, 1f, 0f), -0.4f).rotate(bar.direction)))
        assertEquals(0.4f, m.get(w.id)!!.yaw, 0.02f)
        c.handle(2, PointerPhase.DOWN, ray(0f, -0.1f))
        c.handle(2, PointerPhase.MOVE, ray(-0.5f, -0.3f))
        assertTrue(m.get(w.id)!!.scale > 1.1f)
        c.handle(2, PointerPhase.UP, ray(-0.5f, -0.3f))
        assertFalse(c.isCapturing(1))
    }

    @Test fun closeNeedsReleaseOnSameButton() {
        val m = WindowManager(); val r = Recorder(); val c = InteractionController(m, r)
        val w = m.open(AppType.NOTES, 0f)
        val button = controlLayout(w).first { it.region == Region.CLOSE }
        val close = Ray(Vec3(0f, 0f, 0f), w.point(button.x, button.y).normalized())
        c.handle(1, PointerPhase.DOWN, close); c.handle(1, PointerPhase.UP, ray(0f, 0f))
        assertNotNull(m.get(w.id))
        c.handle(1, PointerPhase.DOWN, close); c.handle(1, PointerPhase.UP, close)
        assertNull(m.get(w.id)); assertEquals(listOf(w.id), r.closed)
    }

    @Test fun theRotateButtonSwitchesAnAppWindowBetweenPortraitAndLandscape() {
        val m = WindowManager(); val c = InteractionController(m, Recorder())
        val w = m.openAnother(AppType.NATIVE, 0f)
        assertTrue(w.height > w.width)
        fun pressRotate() {
            val now = m.get(w.id)!!
            val button = controlLayout(now).first { it.region == Region.ROTATE }
            val aim = Ray(Vec3(0f, 0f, 0f), now.point(button.x, button.y).normalized())
            c.handle(1, PointerPhase.DOWN, aim); c.handle(1, PointerPhase.UP, aim)
        }
        pressRotate()
        val wide = m.get(w.id)!!
        assertEquals(w.height, wide.width, 0f); assertEquals(w.width, wide.height, 0f)
        pressRotate()
        assertEquals(w.width, m.get(w.id)!!.width, 0f); assertEquals(w.height, m.get(w.id)!!.height, 0f)
        // Only Android app windows turn, and the button sits clear of the other controls.
        val notes = m.open(AppType.NOTES, 0f)
        assertTrue(controlLayout(notes).none { it.region == Region.ROTATE })
        for (shape in listOf(w, wide)) {
            val row = controlLayout(shape).filter { it.region != Region.RESIZE && it.region != Region.RESIZE_LEFT }.sortedBy { it.x }
            row.zipWithNext().forEach { (a, b) -> assertTrue(a.x + a.halfWidth < b.x - b.halfWidth) }
        }
    }

    private fun hand(gap: Float, open: Boolean = false): Hand {
        val p = MutableList(21) { Point(0.5f, 0.6f) }
        p[0] = Point(0.5f, 0.8f); p[9] = Point(0.5f, 0.6f); p[5] = Point(0.45f, 0.6f); p[17] = Point(0.58f, 0.62f)
        p[4] = Point(0.45f, 0.5f); p[8] = Point(0.45f + gap, 0.5f)
        if (open) {
            p[8] = Point(0.45f, 0.35f); p[4] = Point(0.25f, 0.6f)
            for ((tip, mid) in listOf(12 to 10, 16 to 14, 20 to 18)) { p[tip] = Point(0.5f, 0.3f); p[mid] = Point(0.5f, 0.5f) }
            p[6] = Point(0.45f, 0.5f)
        }
        return Hand(0, p)
    }

    @Test fun pinchIsDebouncedWithHysteresis() {
        val e = GestureEngine(); var t = 0L
        fun step(gap: Float) = e.update(listOf(hand(gap)), 1f, 33L.let { t += it; t }).single().phase
        assertEquals(PointerPhase.HOVER, step(0.2f))
        assertEquals(PointerPhase.HOVER, step(0.02f))
        assertEquals(PointerPhase.DOWN, step(0.02f))
        assertEquals(PointerPhase.MOVE, step(0.07f)) // between press and release thresholds
        assertEquals(PointerPhase.MOVE, step(0.2f))  // a single noisy frame
        assertEquals(PointerPhase.MOVE, step(0.02f))
        step(0.2f); assertEquals(PointerPhase.UP, step(0.2f))
    }

    @Test fun lostHandCancelsInsteadOfClicking() {
        val e = GestureEngine()
        e.update(listOf(hand(0.02f)), 1f, 10); e.update(listOf(hand(0.02f)), 1f, 40)
        assertTrue(e.update(emptyList(), 1f, 100).isEmpty())
        assertEquals(PointerPhase.CANCEL, e.update(emptyList(), 1f, 400).single().phase)
    }

    @Test fun openPalmHeldOnce() {
        assertTrue(GestureEngine().update(listOf(hand(0f, open = true)), 1f, 1).single().openPalm)
        val hold = PalmHold(500)
        assertFalse(hold.update(true, 0)); assertTrue(hold.update(true, 600)); assertFalse(hold.update(true, 2000))
        hold.update(false, 2100); assertFalse(hold.update(true, 2200)); assertTrue(hold.update(true, 2800))
    }

    @Test fun filterSmoothsJitter() {
        val f = OneEuro(beta = 0f); f.filter(0.5f, 0f)
        assertTrue(abs(f.filter(0.6f, 0.033f) - 0.5f) < 0.05f)
    }

    @Test fun calculator() {
        assertEquals(14.0, Calculator.evaluate("2+3×4"), 1e-9)
        assertEquals(-4.0, Calculator.evaluate("-2^2"), 1e-9)
        assertEquals(5.0, Calculator.evaluate("sqrt(9)+sin(30)*4"), 1e-9)
        assertEquals(0.5, Calculator.evaluate("50%"), 1e-9)
        for (bad in listOf("1/0", "2+", "abc", "(".repeat(100), "-".repeat(150) + "1", ""))
            assertThrows(IllegalArgumentException::class.java) { Calculator.evaluate(bad) }
    }

    @Test fun windowsOpenWhereTheUserLooks() {
        for (pitch in listOf(-0.6f, 0f, 0.5f)) {
            val look = Quat.axisAngle(Vec3(0f, 1f, 0f), -1.4f) * Quat.axisAngle(Vec3(1f, 0f, 0f), pitch)
            val m = WindowManager()
            val w = m.open(AppType.HOME, yawOf(look), pitchOf(look))
            val centre = viewportRay(look, 0.5f, 0.5f, 50f, 2f)
            assertEquals(w.id, m.pick(centre)?.windowId)
            m.arrange(yawOf(look), pitchOf(look))
            assertEquals(Region.CONTENT, m.pick(centre)?.region)
        }
    }

    @Test fun handIdsFollowPositions() {
        val ids = HandIdentity()
        fun at(x: Float) = List(21) { Point(x, 0.5f) }
        val first = ids.assign(listOf(at(0.2f), at(0.8f))).map { it.id }
        assertEquals(2, first.toSet().size)
        assertEquals(first.reversed(), ids.assign(listOf(at(0.78f), at(0.22f))).map { it.id })
        assertEquals(listOf(first[0]), ids.assign(listOf(at(0.24f))).map { it.id })
    }

    private fun kinds(events: List<PressEvent>) = events.map { it.action }

    @Test fun releaseBeforeTwoSecondsIsATap() {
        val g = PressGate(slop = 20f)
        assertTrue(g.down(100f, 100f, 0).isEmpty())
        for (t in 100L..1900L step 100) assertTrue(g.move(103f, 101f, t).isEmpty())
        assertEquals(listOf(PressAction.DOWN, PressAction.UP), kinds(g.up(104f, 101f)))
    }

    @Test fun holdingTwoSecondsIsOneLongPressAndNoClick() {
        val g = PressGate(slop = 20f)
        g.down(100f, 100f, 0)
        val all = (100L..3000L step 100).flatMap { g.move(100f, 100f, it) }
        assertEquals(listOf(PressAction.DOWN, PressAction.LONG_PRESS), kinds(all))
        assertEquals(listOf(PressAction.CANCEL), kinds(g.up(100f, 100f)))
    }

    @Test fun lagSpikeCannotMakeALongPress() {
        val g = PressGate(slop = 20f)
        g.down(100f, 100f, 0)
        assertTrue(g.move(100f, 100f, 5000).isEmpty())
        assertEquals(listOf(PressAction.DOWN, PressAction.UP), kinds(g.up(100f, 100f)))
        g.down(0f, 0f, 10_000) // even a release that arrives very late is a tap
        assertEquals(listOf(PressAction.DOWN, PressAction.UP), kinds(g.up(0f, 0f)))
    }

    @Test fun movingStartsADragAndLostHandNeverClicks() {
        val g = PressGate(slop = 20f)
        g.down(0f, 0f, 0)
        assertEquals(listOf(PressAction.DOWN, PressAction.MOVE), kinds(g.move(60f, 0f, 50)))
        assertEquals(listOf(PressAction.CANCEL), kinds(g.cancel()))
        g.down(0f, 0f, 100)
        assertTrue(g.cancel().isEmpty())
        assertTrue(g.up(0f, 0f).isEmpty())
    }

    @Test fun governorDropsBelow15FpsAndRecoversSlowly() {
        val g = PerformanceGovernor()
        var t = 0L
        fun run(fps: Int, seconds: Int): Int { repeat(seconds * 10) { t += 100; g.update(fps, t) }; return g.level }
        assertEquals(0, run(30, 5))
        assertEquals(0, run(12, 2))
        assertEquals(0, run(30, 1)) // a short dip changes nothing
        assertEquals(1, run(12, 4))
        assertEquals(2, run(10, 8))
        assertEquals(2, run(20, 60)) // between the limits it stays put
        assertEquals(1, run(40, 14))
        assertEquals(0, run(40, 14))
        assertEquals(0, PerformanceGovernor().update(0, 100_000))
    }

    @Test fun animatorFadesInOutAndCanBeInstant() {
        val a = WindowAnimator()
        val w = SpatialWindow(1, AppType.NOTES, 0f, 0f, 2f, 1f, 0.6f)
        assertTrue(a.update(listOf(w), 0.016f, 0).single().alpha < 0.5f)
        var shown = a.update(listOf(w), 0.016f, 0).single()
        repeat(60) { shown = a.update(listOf(w), 0.016f, 0).single() }
        assertEquals(1f, shown.alpha, 0.01f); assertEquals(1f, shown.window.scale, 0.01f)
        assertEquals(1, a.update(emptyList(), 0.016f, 0).size)
        repeat(60) { a.update(emptyList(), 0.016f, 0) }
        assertFalse(a.isVisible(1))
        assertEquals(1f, a.update(listOf(w), 0.016f, 2).single().alpha, 0f)
        assertTrue(a.update(emptyList(), 0.016f, 2).isEmpty())
        val spring = Spring(0f); spring.step(1f, 5f, 16f)
        assertEquals(1f, spring.value, 0.01f)
    }

    @Test fun controlsAreSeparatedAtEverySize() {
        for (app in AppType.entries.filter { it != AppType.DOCK }) for (scale in listOf(0.5f, 1f, 2.2f)) {
            val w = WindowManager().open(app, 0f).copy(scale = scale)
            val all = controlLayout(w)
            val (corners, row) = all.partition { it.region == Region.RESIZE || it.region == Region.RESIZE_LEFT }
            for ((a, b) in row.sortedBy { it.x }.zipWithNext())
                assertTrue("$app $scale ${a.region} ${b.region}", b.x - b.halfWidth - (a.x + a.halfWidth) >= 0.025f)
            assertEquals(setOf(Region.RESIZE, Region.RESIZE_LEFT), corners.map { it.region }.toSet())
            // Each corner handle is clear of the content and of every control in the row.
            for (c in corners) {
                assertTrue(kotlin.math.abs(c.x) - c.halfWidth >= w.w / 2 - 1e-4f)
                for (b in row) assertTrue(
                    "$app $scale ${c.region} ${b.region}",
                    c.y - c.halfHeight - (b.y + b.halfHeight) >= 0.015f || kotlin.math.abs(c.x - b.x) >= c.halfWidth + b.halfWidth
                )
            }
        }
    }

    @Test fun curvedWindowHitsMatchItsSurface() {
        val w = SpatialWindow(1, AppType.MEDIA, 0.4f, 0.2f, 2f, 2f, 1f, curved = true)
        for ((x, y) in listOf(0f to 0f, 0.8f to 0.3f, -0.9f to -0.4f)) {
            val hit = hitTest(Ray(Vec3(0f, 0f, 0f), w.point(x, y).normalized()), w)!!
            assertEquals(x / 2f + 0.5f, hit.u, 1e-3f); assertEquals(0.5f - y, hit.v, 1e-3f)
        }
    }

    @Test fun layoutRoundTripsRelativeToTheHead() {
        val m = WindowManager()
        val a = m.open(AppType.NOTES, 1f)
        m.replace(a.copy(yaw = 1.3f, scale = 1.4f, curved = true))
        m.open(AppType.KEYBOARD, 1f)
        val saved = LayoutCodec.encode(m.windows, 1f, 0f)
        val next = WindowManager()
        next.restore(LayoutCodec.decode(saved, -2f, 0f))
        val back = next.find(AppType.NOTES)!!
        assertEquals(-1.7f, back.yaw, 1e-3f); assertEquals(1.4f, back.scale, 1e-3f); assertTrue(back.curved)
        assertNull(next.find(AppType.KEYBOARD))
        assertTrue(LayoutCodec.decode("junk;NOTES,NaN,0,1,1,false", 0f, 0f).isEmpty())
    }

    @Test fun hoverReportsEnterAndLeave() {
        val events = mutableListOf<String>()
        val m = WindowManager(); val w = m.open(AppType.NOTES, 0f)
        val c = InteractionController(m, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) {}
            override fun onContentHover(windowId: Int, u: Float, v: Float) { events += "in" }
            override fun onHoverEnd(windowId: Int) { events += "out" }
        })
        c.handle(1, PointerPhase.HOVER, ray(0f, 0f)); assertEquals(w.id, c.hovered().single().windowId)
        c.handle(1, PointerPhase.HOVER, ray(2f, 0f)); assertTrue(c.hovered().isEmpty())
        c.handle(1, PointerPhase.HOVER, ray(0f, 0f)); c.retainHovers(emptySet())
        assertEquals(listOf("in", "out", "in", "out"), events)
    }

    @Test fun palmDirectionNeedsKnownSide() {
        // hand(open) has the index knuckle left of the little-finger knuckle.
        val base = hand(0f, open = true)
        assertFalse(palmFacesUser(base))
        assertTrue(palmFacesUser(base.copy(side = Side.LEFT)))
        assertFalse(palmFacesUser(base.copy(side = Side.RIGHT)))
    }

    @Test fun handChoiceAndCalibration() {
        val e = GestureEngine()
        e.configure(GestureConfig(hands = HandChoice.LEFT))
        assertTrue(e.update(listOf(hand(0.02f).copy(side = Side.RIGHT)), 1f, 1).isEmpty())
        assertEquals(1, e.update(listOf(hand(0.02f).copy(side = Side.LEFT)), 1f, 40).size)
        val tuned = calibratedConfig(GestureConfig(), 1.2f, 0.2f)!!
        assertTrue(tuned.pressRatio > 0.2f && tuned.releaseRatio > tuned.pressRatio)
        assertNull(calibratedConfig(GestureConfig(), 0.4f, 0.3f))
    }

    @Test fun pokeClicksWhenTheHandPushesForward() {
        val e = GestureEngine().apply { configure(GestureConfig(style = ClickStyle.POKE)) }
        fun scaled(k: Float): Hand {
            val h = hand(0.2f, open = true)
            return h.copy(points = h.points.map { Point(0.5f + (it.x - 0.5f) * k, 0.6f + (it.y - 0.6f) * k) })
        }
        var t = 0L
        fun step(k: Float) = e.update(listOf(scaled(k)), 1f, 33L.let { t += it; t }).single().phase
        repeat(5) { assertEquals(PointerPhase.HOVER, step(1f)) }
        step(1.15f); assertEquals(PointerPhase.DOWN, step(1.15f))
        step(1f); assertEquals(PointerPhase.UP, step(1f))
    }

    @Test fun gazeAimsWithHeadAndDragsWithHand() {
        val g = GazeAim()
        fun at(phase: PointerPhase, x: Float) = g.position(PointerState(0, phase, Point(x, 0.5f), false))
        assertEquals(0.5f, at(PointerPhase.HOVER, 0.9f).x, 0f)
        assertEquals(0.5f, at(PointerPhase.DOWN, 0.9f).x, 0f)
        assertEquals(0.4f, at(PointerPhase.MOVE, 0.8f).x, 1e-4f)
        assertEquals(0.4f, at(PointerPhase.UP, 0.8f).x, 1e-4f)
        assertEquals(0.5f, at(PointerPhase.HOVER, 0.1f).x, 0f)
    }

    @Test fun voiceCommandsInEnglish() {
        val c = VoiceCommands()
        assertEquals(VoiceCommand.Open(AppType.BROWSER), c.parse("Open the browser, please."))
        assertEquals(VoiceCommand.Close(AppType.NOTES), c.parse("close notes"))
        assertEquals(VoiceCommand.Open(AppType.CENTER), c.parse("show control center"))
        assertNull(c.parse("how do I open the browser on my laptop"))
        assertNull(c.parse("open the door"))
    }

    @Test fun destructiveCommandsNeedConfirmation() {
        val c = VoiceCommands()
        assertEquals(CommandResult.AskToConfirm(VoiceCommand.CloseAll), c.handle("close all", 0))
        assertEquals(CommandResult.Run(VoiceCommand.CloseAll), c.handle("Confirm.", 5_000))
        assertNull(c.handle("confirm", 6_000))
        c.handle("exit", 0); assertEquals(CommandResult.Cancelled, c.handle("cancel", 1))
        c.handle("exit", 0); assertEquals(CommandResult.Run(VoiceCommand.Recenter), c.handle("recenter", 1))
        assertNull(c.handle("confirm", 2))
    }

    @Test fun suggestionsLearnAndPersist() {
        val s = WordSuggester()
        assertEquals("hello", s.suggest("hel").first())
        assertEquals("Hello", s.suggest("Hel").first())
        repeat(3) { s.learn("helicopter") }
        assertEquals("helicopter", WordSuggester(s.state()).suggest("hel").first())
        s.learn("a1b2c3"); s.learn("ab")
        assertFalse(s.state().contains("a1b2"))
        assertEquals("wor", s.currentWord("hello wor"))
        assertEquals("", s.currentWord("hello "))
        assertTrue(s.suggest("").isEmpty())
        val small = WordSuggester(limit = 2)
        listOf("alpha", "bravo", "charlie").forEach(small::learn)
        assertFalse(small.state().contains("alpha"))
        assertTrue(WordSuggester("garbage\nx\ty").state().isEmpty())
    }

    @Test fun thereAreOverFiftyOfflineCommandsAndEveryPhraseWorks() {
        val c = VoiceCommands()
        assertTrue(Act.entries.size > 50)
        for (act in Act.entries) for (phrase in act.phrases) assertEquals(phrase, VoiceCommand.Do(act), c.parse(phrase))
    }

    @Test fun spokenTextKeepsTheUsersSpelling() {
        val c = VoiceCommands()
        assertEquals(VoiceCommand.Type("hello"), c.parse("type hello"))
        assertEquals(VoiceCommand.Type("Hello World"), c.parse("Please, type Hello World."))
        assertEquals(VoiceCommand.Search("pizza near me"), c.parse("search for pizza near me"))
        assertEquals(VoiceCommand.GoTo("wikipedia dot org"), c.parse("go to wikipedia dot org"))
        assertEquals(VoiceCommand.Do(Act.PAGE_TOP), c.parse("go to top"))
        assertEquals(VoiceCommand.ClickLabel("Sign in"), c.parse("click on Sign in"))
        assertEquals(VoiceCommand.Timer(5), c.parse("set a timer for 5 minutes"))
        assertEquals(VoiceCommand.AddTask("buy milk"), c.parse("add task buy milk"))
        assertEquals(VoiceCommand.Open(AppType.WEATHER), c.parse("open weather"))
        assertNull(c.parse("type"))
        assertNull(c.parse("what is the capital of France"))
    }

    @Test fun aiCanOnlyUseTheCommandList() {
        val plan = AiControl.parse("DO: open browser\nDO: search for cats\nDO: format the phone\nSAY: Searching for cats.")
        assertEquals(listOf(VoiceCommand.Open(AppType.BROWSER), VoiceCommand.Search("cats")), plan.steps)
        assertEquals(listOf("format the phone"), plan.rejected)
        assertEquals("Searching for cats.", plan.say)
        val chat = AiControl.parse("open browser")
        assertTrue(chat.steps.isEmpty())
        assertEquals("open browser", chat.say)
        assertEquals(AiControl.MAX_STEPS, AiControl.parse(List(20) { "DO: scroll down" }.joinToString("\n")).steps.size)
        assertTrue(AiControl.needsConfirmation(VoiceCommand.CloseAll))
        assertTrue(AiControl.needsConfirmation(VoiceCommand.ClickLabel("Pay now")))
        assertTrue(AiControl.needsConfirmation(VoiceCommand.Do(Act.CLICK)))
        assertFalse(AiControl.needsConfirmation(VoiceCommand.ClickLabel("Images")))
        assertFalse(AiControl.needsConfirmation(VoiceCommand.Search("cats")))
        assertTrue(AiControl.systemPrompt(AppType.BROWSER).contains("scroll down"))
    }

    @Test fun unitConversions() {
        fun unit(category: String, symbol: String) = Units.categories.getValue(category).first { it.symbol == symbol }
        assertEquals(1000.0, Units.convert(1.0, unit("length", "km"), unit("length", "m")), 1e-9)
        assertEquals(212.0, Units.convert(100.0, unit("temperature", "°C"), unit("temperature", "°F")), 1e-9)
        assertEquals(273.15, Units.convert(32.0, unit("temperature", "°F"), unit("temperature", "K")), 1e-9)
    }

    @Test fun game2048MergesEachTileOnce() {
        val game = Game2048(kotlin.random.Random(1))
        game.load(intArrayOf(2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertTrue(game.move(Slide.LEFT))
        assertEquals(4, game.cells[0]); assertEquals(4, game.cells[1]); assertEquals(8, game.score)
        game.load(intArrayOf(2, 4, 2, 4, 4, 2, 4, 2, 2, 4, 2, 4, 4, 2, 4, 2))
        assertTrue(game.over()); assertFalse(game.move(Slide.UP))
    }

    @Test fun ticTacToeComputerNeverLosesAndTasksRoundTrip() {
        fun play(board: CharArray) {
            // The person tries every move; the computer answers with its best one.
            for (i in 0..8) {
                if (board[i] != ' ') continue
                val next = board.copyOf().also { it[i] = 'X' }
                assertNotEquals('X', TicTacToe.winner(next))
                val reply = TicTacToe.bestMove(next, 'O')
                if (reply < 0 || next.none { it == ' ' }) continue
                next[reply] = 'O'
                if (TicTacToe.winner(next) == null) play(next)
            }
        }
        play(CharArray(9) { ' ' })
        val decoded = TaskCodec.decode(TaskCodec.encode(listOf(Task("a\tb", true), Task("c"))))
        assertEquals(listOf("a b", "c"), decoded.map { it.text }); assertTrue(decoded[0].done)
    }

    @Test fun freeResizeChangesWidthAndHeightSeparatelyAndIsRemembered() {
        val manager = WindowManager()
        val window = manager.open(AppType.NOTES, 0f)
        val controller = InteractionController(manager, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) {}
        }).apply { freeResize = true }
        val corner = controlLayout(window).first { it.region == Region.RESIZE }
        fun aim(x: Float, y: Float) = window.point(x, y).let { Ray(Vec3(0f, 0f, 0f), it * (1f / it.length)) }
        controller.handle(1, PointerPhase.DOWN, aim(corner.x, corner.y))
        controller.handle(1, PointerPhase.MOVE, aim(corner.x + 0.1f, corner.y))
        controller.handle(1, PointerPhase.UP, aim(corner.x + 0.1f, corner.y))
        val wider = manager.get(window.id)!!
        assertEquals(window.width + 0.1f, wider.width, 0.01f)
        assertEquals(window.height, wider.height, 0.01f)
        val back = LayoutCodec.decode(LayoutCodec.encode(manager.windows, 0f, 0f), 0f, 0f).single()
        assertEquals(wider.width, back.width, 1e-4f)
        val old = LayoutCodec.decode("NOTES,0.0,0.0,1.7,1.0,false", 0f, 0f).single()
        assertEquals(0f, old.width, 0f)
    }

    @Test fun headsetPicturesMoveIndependentlyAndTheGapPushesThemApart() {
        val plain = HeadsetFit()
        assertEquals(EyeRect(0, 0, 1200, 1080), plain.eye(0, 2400, 1080))
        assertEquals(EyeRect(1200, 0, 1200, 1080), plain.eye(1, 2400, 1080))
        val apart = HeadsetFit(gap = 0.1f, width = 0.8f, height = 0.8f)
        assertEquals(0, apart.eye(0, 2400, 1080).x)
        assertEquals(1200 + 120 + 120, apart.eye(1, 2400, 1080).x)
        val moved = apart.dragged(0, 0.05f, 0.1f)
        assertEquals(apart.eye(0, 2400, 1080).x + 120, moved.eye(0, 2400, 1080).x)
        assertEquals(apart.eye(0, 2400, 1080).y + 108, moved.eye(0, 2400, 1080).y)
        assertEquals(apart.eye(1, 2400, 1080), moved.eye(1, 2400, 1080))
        val tiny = apart.scaled(0.01f)
        assertEquals(HeadsetFit.MIN_SIZE, tiny.width, 1e-4f)
        assertEquals(tiny.width, tiny.height, 1e-4f)
        val wide = HeadsetFit(width = 1f, height = 0.5f).scaled(2f)
        assertEquals(0.5f, wide.height, 1e-4f)
        assertEquals(HeadsetFit.MAX_MOVE, plain.dragged(1, 5f, -5f).rightX, 1e-4f)
    }

    @Test fun headsetCommandsAreUnderstoodAndThePhoneAppListIsGone() {
        val commands = VoiceCommands()
        assertEquals(VoiceCommand.Do(Act.GAP_WIDER), (commands.handle("wider gap", 0) as CommandResult.Run).command)
        assertEquals(VoiceCommand.Open(AppType.FIT), (commands.handle("open screen fit", 0) as CommandResult.Run).command)
        assertNull(commands.handle("open my apps", 0))
        val phrases = Act.entries.flatMap { act -> act.phrases.map(VoiceCommands::normalize) }
        assertEquals(phrases.size, phrases.toSet().size)
    }

    private fun command(text: String) = VoiceCommands().parse(text)

    @Test fun routinesAcceptOnlyBuiltInStepsAndNeverReplaceACommand() {
        val book = RoutineBook.parse("""
            morning = open browser; open tasks; arrange
            close all = open notes
            confirm = open notes
            bad = open notes; format the phone
            no steps =
            Morning = open clock
        """.trimIndent())
        assertEquals(listOf("morning"), book.routines.map { it.name })
        assertEquals(3, book.find("Morning!")!!.steps.size)
        assertNull(book.find("good evening"))
        assertEquals(
            listOf(RoutineBook.Kind.NAME_TAKEN, RoutineBook.Kind.NAME_TAKEN, RoutineBook.Kind.UNKNOWN_STEP, RoutineBook.Kind.FORMAT, RoutineBook.Kind.NAME_TAKEN),
            book.problems.map { it.kind }
        )
    }

    @Test fun remindersAreUnderstood() {
        assertEquals(VoiceCommand.Remind(10, "call Mom"), command("remind me in 10 minutes to call Mom"))
        assertEquals(VoiceCommand.Remind(120, "water the plants"), command("remind me to water the plants in two hours".replace("two", "2")))
        assertNull(command("remind me to sleep"))
        assertNull(command("remind me in 10 minutes"))
        assertNull(command("remind me in 999999 hours to rest"))
        assertEquals(VoiceCommand.Workspace(Space.STUDY, false), command("study mode"))
        assertTrue(AiControl.needsConfirmation(command("save work space")!!))
    }

    @Test fun eventsSurviveStorageAndRingOnce() {
        val events = listOf(CalendarEvent(1, 5_000, "a\tb"), CalendarEvent(2, 9_000, "later"), CalendarEvent(3, 1_000, "done", true))
        val loaded = EventCodec.decode(EventCodec.encode(events))
        assertEquals("a b", loaded[0].title)
        assertEquals(listOf(1L), EventCodec.due(loaded, 6_000).map { it.id })
        val many = (1..EventCodec.MAX_EVENTS).map { CalendarEvent(it.toLong(), it.toLong(), "x", it == 7) }
        val full = EventCodec.add(many, CalendarEvent(999, 5, "new"))
        assertEquals(EventCodec.MAX_EVENTS, full.size)
        assertTrue(full.none { it.id == 7L })
    }

    @Test fun subtitlesReadSrtAndVttAndFollowTheTime() {
        val srt = Subtitles.parse("\uFEFF1\r\n00:00:01,000 --> 00:00:02,500\r\n<i>Hello</i>\r\nthere\r\n\r\n2\r\n00:01:00,000 --> 00:01:01,000\r\nمرحبا\r\n")
        assertEquals("Hello\nthere", srt.textAt(1_000))
        assertEquals("", srt.textAt(2_500))
        assertEquals("مرحبا", srt.textAt(60_500))
        assertEquals("", srt.textAt(0))
        val vtt = Subtitles.parse("WEBVTT\n\n00:03.5 --> 00:04.000 align:start\nShort form")
        assertEquals("Short form", vtt.textAt(3_600))
        assertTrue(Subtitles.parse("not subtitles").cues.isEmpty())
    }

    @Test fun soundFromTheRightIsLouderAndEarlierInTheRightEar() {
        val right = SpatialAudio.mix(1.5708f, 44_100)
        assertTrue(right.rightGain > right.leftGain)
        assertEquals(0, right.rightDelay)
        assertTrue(right.leftDelay in 20..35)
        val ahead = SpatialAudio.mix(0f, 44_100)
        assertEquals(ahead.leftGain, ahead.rightGain, 0f)
        assertEquals(0, ahead.leftDelay + ahead.rightDelay)
        val stereo = SpatialAudio.render(shortArrayOf(1000), right)
        assertEquals((right.leftDelay + 1) * 2, stereo.size)
        assertEquals(1000.toShort(), stereo[1])
    }

    @Test fun theStartingShortcutExampleWorks() {
        for (language in listOf("values")) {
            val strings = java.io.File("app/src/main/res/$language/strings.xml").takeIf { it.exists() }
                ?: java.io.File("../app/src/main/res/$language/strings.xml")
            val example = Regex("<string name=\"routines_example\">(.*?)</string>").find(strings.readText())!!.groupValues[1]
            val book = RoutineBook.parse(example)
            assertEquals(language, 0, book.problems.size)
            assertEquals(language, 3, book.routines.single().steps.size)
        }
    }

    /** A made-up hand: wrist at the bottom, each named finger straight (up) or folded (back). */
    private fun posedHand(vararg straight: Int, thumbOut: Boolean = false, thumbUp: Boolean = false): Hand {
        val p = MutableList(21) { Point(0.5f, 0.8f) }
        val bases = listOf(5 to 0.43f, 9 to 0.49f, 13 to 0.55f, 17 to 0.61f)
        bases.forEachIndexed { i, (base, x) ->
            val spread = (x - 0.52f)
            p[base] = Point(x, 0.6f)
            p[base + 1] = Point(x + spread * 0.3f, 0.52f)
            if (i in straight) {
                p[base + 2] = Point(x + spread * 0.6f, 0.45f); p[base + 3] = Point(x + spread * 0.9f, 0.38f)
            } else {
                p[base + 2] = Point(x, 0.58f); p[base + 3] = Point(x, 0.64f)
            }
        }
        p[1] = Point(0.43f, 0.76f); p[2] = Point(0.38f, 0.70f)
        when {
            thumbUp -> { p[3] = Point(0.36f, 0.55f); p[4] = Point(0.35f, 0.30f) }
            thumbOut -> { p[3] = Point(0.33f, 0.67f); p[4] = Point(0.26f, 0.64f) }
            else -> { p[3] = Point(0.43f, 0.66f); p[4] = Point(0.50f, 0.65f) }
        }
        return Hand(1, p)
    }

    @Test fun handPosesAreToldApartAndAPinchIsNeverOne() {
        assertEquals(HandPose.VICTORY, classifyPose(posedHand(0, 1), 1f, 0.9f))
        assertEquals(HandPose.THREE, classifyPose(posedHand(0, 1, 2), 1f, 0.9f))
        assertEquals(HandPose.HORNS, classifyPose(posedHand(0, 3), 1f, 0.9f))
        assertEquals(HandPose.CALL, classifyPose(posedHand(3, thumbOut = true), 1f, 0.9f))
        assertEquals(HandPose.THUMB_UP, classifyPose(posedHand(thumbUp = true), 1f, 0.9f))
        assertNull(classifyPose(posedHand(0, 1), 1f, 0.2f))
        assertNull(classifyPose(posedHand(), 1f, 0.9f))
        assertNull(classifyPose(posedHand(0, 1, 2, 3, thumbOut = true), 1f, 0.9f))
        assertEquals(HandPose.FOUR, classifyPose(posedHand(0, 1, 2, 3), 1f, 0.9f))
        assertEquals(HandPose.LOVE, classifyPose(posedHand(0, 3, thumbOut = true), 1f, 0.9f))
        // Every shape has a job of its own from the start, and no two share one.
        assertEquals(HandPose.entries.size, HandPose.entries.map { it.usual }.toSet().size)
        assertFalse(HandPose.entries.any { it.usual == PoseAction.NOTHING })
    }

    @Test fun aHeldPoseFiresOnceUntilLetGo() {
        val hold = PoseHold(1000)
        assertNull(hold.update(HandPose.VICTORY, 0))
        assertNull(hold.update(HandPose.VICTORY, 999))
        assertEquals(HandPose.VICTORY, hold.update(HandPose.VICTORY, 1000))
        assertNull(hold.update(HandPose.VICTORY, 5000))
        assertNull(hold.update(null, 5100))
        assertNull(hold.update(HandPose.VICTORY, 5200))
        assertEquals(HandPose.VICTORY, hold.update(HandPose.VICTORY, 6200))
    }

    @Test fun everyPoseActionIsARealCommand() {
        val parser = VoiceCommands()
        PoseAction.entries.mapNotNull { it.say }.forEach { assertNotNull(it, parser.parse(it)) }
    }

    @Test fun trackingProblemsAreNamed() {
        assertEquals(listOf(TrackingProblem.NO_HAND), TrackingAdvice.problems(TrackingSample(0, 40)))
        assertEquals(listOf(TrackingProblem.SLOW, TrackingProblem.TOO_FAR, TrackingProblem.AT_EDGE),
            TrackingAdvice.problems(TrackingSample(1, 300, 0.05f, true)))
        assertEquals(listOf(TrackingProblem.FAILED), TrackingAdvice.problems(TrackingSample(0, 0, error = "x")))
        assertTrue(TrackingAdvice.problems(TrackingSample(1, 60, 0.3f)).isEmpty())
    }

    @Test fun theMouseCursorStaysInViewAndARestingStickDoesNotDrift() {
        val cursor = AirCursor()
        cursor.stick(0.1f, -0.15f, 0.1f)
        assertEquals(0.5f, cursor.x, 0f); assertEquals(0.5f, cursor.y, 0f)
        cursor.stick(1f, 0f, 0.1f)
        assertTrue(cursor.x > 0.55f)
        cursor.move(9f, -9f)
        assertEquals(0.98f, cursor.x, 1e-5f); assertEquals(0.02f, cursor.y, 1e-5f)
    }

    @Test fun crashReportsNeverContainErrorMessages() {
        val error = IllegalStateException("password hunter2 in https://secret.example", RuntimeException("token abc"))
        val report = CrashText.of(error)
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("Caused by: java.lang.RuntimeException"))
        assertTrue(listOf("hunter2", "secret.example", "token abc").none { it in report })
    }

    @Test fun suggestionsPredictTheNextWordAndFixSlips() {
        val words = WordSuggester()
        repeat(3) { words.learn("morning", "good") }
        words.learn("luck", "good")
        assertEquals(listOf("morning", "luck"), words.suggest("", previous = "Good"))
        assertEquals("luck", words.suggest("l", previous = "good").first())
        assertTrue("tomorrow" in words.suggest("tomorow"))
        assertTrue("weather" in words.suggest("waether"))
        assertEquals("good", words.previousWord("very good mor"))
        assertEquals("good", words.previousWord("good "))
        assertEquals("", words.previousWord("good. "))
        val again = WordSuggester(words.state())
        assertEquals(listOf("morning", "luck"), again.suggest("", previous = "good"))
        assertTrue(WordSuggester.oneSlip("helo", "hello"))
        assertFalse(WordSuggester.oneSlip("hat", "dog"))
    }

    @Test fun batteryUseIsUnknownUntilEnoughHasBeenMeasured() {
        val drain = BatteryDrain()
        drain.add(0, 80, false)
        assertNull(drain.perHour(299_000, 79))
        assertEquals(12, drain.perHour(600_000, 78))
        drain.add(700_000, 78, true)
        assertNull(drain.perHour(1_200_000, 90))
        drain.add(1_200_000, 90, false)
        assertNull(drain.perHour(1_300_000, 90))
    }

    @Test fun theFrameLogKeepsOnlyTheLastMinute() {
        val log = FrameLog(3)
        listOf(2, 30, 40, 50).forEach(log::add)
        assertEquals(40, log.average())
        assertEquals(30, log.lowest())
    }

    @Test fun cameraAndScenePicturesShareOneFieldOfView() {
        assertEquals(50f, croppedFov(50f, 4f / 3f), 0.01f)
        assertEquals(50f, croppedFov(50f, 1.1f), 0.01f)
        assertEquals(31.3f, croppedFov(50f, 2400f / 1080f), 0.1f)
    }

    @Test fun walkingKeepsWindowsInTheRoom() {
        val manager = WindowManager()
        val first = manager.open(AppType.NOTES, 0f)
        val place = first.center
        manager.viewer = Vec3(1f, 0f, -0.5f)
        assertEquals(place, manager.get(first.id)!!.center)
        val second = manager.open(AppType.CLOCK, 0f)
        assertEquals(manager.viewer, second.anchor)
        manager.shift(Vec3(0f, 0f, 1f))
        assertEquals(place + Vec3(0f, 0f, 1f), manager.get(first.id)!!.center)
    }

    @Test fun raysFromAWalkingViewerHitFlatAndCurvedWindows() {
        for (curved in listOf(false, true)) {
            val win = SpatialWindow(1, AppType.NOTES, 0f, 0f, 2f, 1f, 0.8f, curved = curved)
            val from = Vec3(0.3f, 0.1f, -0.5f)
            val target = win.point(0.2f, 0.15f)
            val (t, x, y) = planeHit(Ray(from, (target - from).normalized()), win)!!
            assertEquals((target - from).length, t, 0.01f)
            assertEquals(0.2f, x, 0.01f)
            assertEquals(0.15f, y, 0.01f)
        }
    }

    @Test fun grabbingAfterWalkingDoesNotMoveTheWindow() {
        val manager = WindowManager()
        val win = manager.open(AppType.NOTES, 0f)
        val controller = InteractionController(manager, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) {}
        })
        val from = Vec3(0.8f, 0f, 0f)
        val bar = win.point(0f, win.h / 2 + SpatialWindow.BAR / 2)
        val ray = Ray(from, (bar - from).normalized())
        controller.handle(1, PointerPhase.DOWN, ray)
        controller.handle(1, PointerPhase.MOVE, ray)
        assertEquals(0f, (manager.get(win.id)!!.center - win.center).length, 0.02f)
        assertEquals(from, manager.get(win.id)!!.anchor)
    }

    @Test fun poseFusionStartsWithoutAJumpAndSurvivesLostTracking() {
        fun turn(yaw: Float) = Quat.axisAngle(Vec3(0f, 1f, 0f), -yaw)
        val fusion = PoseFusion()
        assertEquals(turn(0.4f), fusion.pose(turn(0.4f)).orientation)
        // The tracker has its own idea of forward and of where the middle is.
        fusion.tracked(turn(2.0f), Vec3(5f, 1f, 5f), turn(0.4f))
        var pose = fusion.pose(turn(0.4f))
        assertEquals(0.4f, yawOf(pose.orientation), 0.001f)
        assertEquals(0f, pose.position.length, 0.001f)
        // One step along the direction faced is one step forward in the app too.
        fusion.tracked(turn(2.0f), Vec3(5f, 1f, 5f) + direction(2.0f, 0f), turn(0.4f))
        pose = fusion.pose(turn(0.4f))
        assertEquals(0f, (pose.position - direction(0.4f, 0f)).length, 0.001f)
        // Lost: the place stays, and the motion sensor keeps turning the view.
        fusion.lost()
        val lost = fusion.pose(turn(0.9f))
        assertEquals(0.9f, yawOf(lost.orientation), 0.001f)
        assertEquals(pose.position, lost.position)
        fusion.recenter(turn(0.9f))
        assertEquals(0f, yawOf(fusion.pose(turn(0.9f)).orientation), 0.001f)
        assertEquals(0f, fusion.pose(turn(0.9f)).position.length, 0.001f)
    }

    @Test fun pictureCoordinatesTurnBack() {
        assertEquals(Pair(0.2f, 0.9f), beforeTurn(0.1f, 0.2f, 90))
        assertEquals(Pair(0.9f, 0.8f), beforeTurn(0.1f, 0.2f, 180))
        assertEquals(Pair(0.8f, 0.1f), beforeTurn(0.1f, 0.2f, 270))
        assertEquals(Pair(0.1f, 0.2f), beforeTurn(0.1f, 0.2f, 360))
        val map = Affine.fromCorners(floatArrayOf(1f, 0f, 1f, 1f, 0f, 0f))
        assertEquals(Pair(0.75f, 0.5f), map.map(0.5f, 0.25f))
        val matrix = Affine.textureMatrix(floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f))
        assertEquals(-1f, matrix[5], 0f)
        assertEquals(1f, matrix[13], 0f)
    }

    @Test fun yuvBecomesTheRightColours() {
        val out = IntArray(4)
        // A 2x2 picture with padded rows and interleaved colour samples.
        yuvToArgb(byteArrayOf(0, -1, 0, 0, 76, 76, 0, 0), byteArrayOf(128.toByte(), 0), byteArrayOf(128.toByte(), 0), 2, 2, 4, 2, 2, out)
        assertEquals(0xFF000000.toInt(), out[0])
        assertEquals(0xFFFFFFFF.toInt(), out[1])
        yuvToArgb(ByteArray(4) { 76 }, byteArrayOf(85), byteArrayOf(-1), 2, 2, 2, 1, 1, out)
        assertTrue(out.all { (it shr 16 and 255) > 250 && (it shr 8 and 255) < 5 && (it and 255) < 5 })
    }

    @Test fun heatTightensAtOnceAndRelaxesSlowly() {
        val policy = ThermalPolicy(coolAfterMs = 30_000)
        assertEquals(HeatLimits.NONE, policy.update(0, Float.NaN, 0))
        assertEquals(1, policy.update(0, 0.97f, 1000).maxQuality)
        assertTrue(policy.update(4, Float.NaN, 2000).warn)
        assertTrue(policy.update(0, Float.NaN, 3000).warn)
        assertEquals(3, policy.step)
        policy.update(0, Float.NaN, 33_000)
        assertEquals(2, policy.step)
        policy.update(0, Float.NaN, 40_000)
        assertEquals(2, policy.step)
        policy.update(0, Float.NaN, 63_000)
        policy.update(0, Float.NaN, 93_000)
        assertEquals(HeatLimits.NONE, policy.update(0, Float.NaN, 94_000))
    }

    @Test fun deviceReportListsWhatPassedFailedAndWasSkipped() {
        val report = DeviceReport()
        report.observe(Check.HAND_SEEN, false, "none")
        assertEquals(Outcome.NOT_RUN, report.get(Check.HAND_SEEN).outcome)
        report.observe(Check.HAND_SEEN, true, "40 ms")
        report.observe(Check.HAND_SEEN, false, "gone")
        report.set(Check.SPEAKER, false)
        val text = report.text(listOf("Android 14"))
        assertTrue(text.contains("PASS    HAND_SEEN - 40 ms"))
        assertTrue(text.contains("FAIL    SPEAKER"))
        assertTrue(text.endsWith("Passed 1, failed 1, not run ${Check.entries.size - 2}"))
        assertEquals(-90.3f, peakDb(ShortArray(4)), 0.1f)
        assertEquals(0f, peakDb(shortArrayOf(Short.MIN_VALUE)), 0.01f)
    }

    @Test fun inputUsesTheGeometryOnScreen() {
        val m = WindowManager(); val w = m.open(AppType.NOTES, 0f)
        // The target has jumped to the right, but the frame on screen still shows it ahead.
        m.replace(w.copy(yaw = 1.2f))
        m.present(listOf(w))
        assertEquals(w.id, m.pick(forward)?.windowId)
        assertNull(m.pick(ray(1.2f, 0f)))
        m.present(listOf(m.get(w.id)!!))
        assertNull(m.pick(forward))
        assertEquals(w.id, m.pick(ray(1.2f, 0f))?.windowId)
    }

    @Test fun closingAndMinimizedWindowsTakeNoInput() {
        val m = WindowManager(); val w = m.open(AppType.NOTES, 0f); m.present(listOf(w))
        m.minimize(w.id); assertNull(m.pick(forward))
        m.close(w.id); assertNull(m.pick(forward))
    }

    @Test fun overlappingPickMatchesWhatIsPaintedOnTop() {
        val m = WindowManager()
        val first = m.open(AppType.NOTES, 0f); val second = m.open(AppType.CLOCK, 0f)
        // Same distance, angled apart: their planes cross, so ray depth disagrees with paint order.
        m.replace(first.copy(yaw = -0.15f)); m.replace(second.copy(yaw = 0.15f))
        for (aim in listOf(-0.08f, 0f, 0.08f)) assertEquals(second.id, m.pick(ray(aim, 0f))?.windowId)
        m.focus(first.id)
        for (aim in listOf(-0.08f, 0f, 0.08f)) assertEquals(first.id, m.pick(ray(aim, 0f))?.windowId)
        assertEquals(first.id, paintOrder(m.windows, forward.origin).last().id)
        // A nearer window wins whatever the focus is.
        m.replace(m.get(second.id)!!.copy(distance = 1.2f))
        assertEquals(second.id, m.pick(forward)?.windowId)
    }

    @Test fun animatorKeepsFocusOrderAndHeldWindowsDoNotLag() {
        val m = WindowManager(); val a = WindowAnimator()
        val first = m.open(AppType.NOTES, 0f); val second = m.open(AppType.CLOCK, 0f)
        a.update(m.windows, 0.016f, 0)
        m.focus(first.id)
        assertEquals(listOf(second.id, first.id), a.update(m.windows, 0.016f, 0).map { it.window.id })
        m.replace(m.get(first.id)!!.copy(yaw = 0.8f, distance = 2.4f))
        assertTrue(a.update(m.windows, 0.016f, 0).last().window.yaw < 0.7f)
        val held = a.update(m.windows, 0.016f, 0, setOf(first.id)).last().window
        assertEquals(0.8f, held.yaw, 1e-5f); assertEquals(2.4f, held.distance, 1e-5f)
    }

    @Test fun grabbingAMovingWindowDoesNotJump() {
        val m = WindowManager(); val w = m.open(AppType.NOTES, 0f)
        val c = InteractionController(m, Recorder())
        m.present(listOf(w))
        m.replace(w.copy(yaw = 0.5f))
        val grab = controlLayout(w).first { it.region == Region.GRAB }
        val point = w.point(grab.x, grab.y)
        val at = Ray(Vec3(0f, 0f, 0f), point * (1f / point.length))
        c.handle(1, PointerPhase.DOWN, at)
        c.handle(1, PointerPhase.MOVE, at)
        assertEquals(0f, m.get(w.id)!!.yaw, 1e-3f)
        assertEquals(w.pitch, m.get(w.id)!!.pitch, 1e-3f)
    }

    @Test fun skippingATutorialLessonDoesNotMasterIt() {
        val t = TutorialProgress()
        repeat(Lesson.entries.size) { t.begin(0); t.skip() }
        assertNull(t.current); assertTrue(t.practised.isEmpty()); assertEquals("", t.encode())
    }

    @Test fun tutorialCountsOnlyActionsDoneDuringTheLesson() {
        val t = TutorialProgress()
        t.begin(4); assertFalse(t.observe(4))
        assertTrue(t.observe(5)); assertEquals(Lesson.SCROLL, t.current)
        t.skip(); assertEquals(Lesson.MOVE, t.current)
        t.begin(2); assertFalse(t.observe(2)); assertTrue(t.observe(3))
        assertEquals(setOf(Lesson.TAP, Lesson.MOVE), t.practised)
        // Saved results survive a replay and unknown names are ignored.
        val again = TutorialProgress(t.encode() + ",NOPE")
        again.skip(); assertEquals(setOf(Lesson.TAP, Lesson.MOVE), again.practised)
        again.restart(); assertEquals(Lesson.TAP, again.current)
    }

    @Test fun anyNumberOfAndroidAppWindowsStayOpen() {
        val manager = WindowManager()
        manager.open(AppType.HOME, 0f)
        val library = manager.open(AppType.NATIVE_APPS, 0f)
        val apps = List(40) { manager.openAnother(AppType.NATIVE, 0f) }
        assertEquals(40, manager.windows.count { it.app == AppType.NATIVE })
        assertNotNull(manager.get(library.id))
        assertNotNull(manager.find(AppType.HOME))
        assertEquals(apps.last().id, manager.focused?.id)
        // The first dozen each get a place of their own.
        val first = apps.take(12)
        for (a in first) for (b in first) if (a.id != b.id) {
            assertTrue(abs(a.yaw - b.yaw) >= 0.45f || abs(a.pitch - b.pitch) >= 0.6f)
        }
        assertTrue(apps.all { abs(it.pitch) <= 1.1f })
    }

    @Test fun theNewestAppWindowIsNeverHiddenBehindOlderOnes() {
        val manager = WindowManager()
        repeat(40) {
            val window = manager.openAnother(AppType.NATIVE, 0f)
            val toIt = Ray(Vec3(0f, 0f, 0f), window.center.normalized())
            assertEquals("window ${it + 1}", window.id, manager.pick(toIt)?.windowId)
        }
    }

    @Test fun askingForAnOpenAppPutsItsWindowInFrontOfNearerOnes() {
        val m = WindowManager()
        val first = m.openAnother(AppType.NATIVE, 0f)
        m.bringForward(first.id, 0f, 0f)
        val second = m.openAnother(AppType.NATIVE, 0f)
        val ahead = Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        assertEquals(first.id, m.pick(ahead)?.windowId)
        m.bringForward(second.id, 0f, 0f)
        assertEquals(second.id, m.pick(ahead)?.windowId)
        assertEquals(second.id, m.focused?.id)
        m.bringForward(first.id, 0f, 0f)
        assertEquals(first.id, m.pick(ahead)?.windowId)
    }

    @Test fun aNewWindowDoesNotPushOutARunningAndroidApp() {
        val manager = WindowManager(maxWindows = 4)
        manager.open(AppType.HOME, 0f)
        val first = manager.openAnother(AppType.NATIVE, 0f)
        val second = manager.openAnother(AppType.NATIVE, 0f)
        val notes = manager.open(AppType.NOTES, 0f)
        val evicted = mutableListOf<Int>()
        manager.open(AppType.CLOCK, 0f) { evicted += it }
        assertEquals(listOf(notes.id), evicted)
        assertNotNull(manager.get(first.id))
        assertNotNull(manager.get(second.id))
    }

    @Test fun nativeSetupAsksForOneStepAtATime() {
        val fresh = LinkStatus(34, developerOptions = false, paired = false)
        assertEquals(NativeState.DEVELOPER_OPTIONS, NativeApps.state(fresh))
        assertEquals(NativeState.PAIR, NativeApps.state(fresh.copy(developerOptions = true)))
        val paired = fresh.copy(developerOptions = true, paired = true)
        assertEquals(NativeState.CONNECT, NativeApps.state(paired))
        assertEquals(NativeState.CONNECTING, NativeApps.state(paired.copy(connecting = true)))
        assertEquals(NativeState.READY, NativeApps.state(paired.copy(serverUid = 2000)))
        // A helper that is already running stays usable, but root is never accepted.
        assertEquals(NativeState.READY, NativeApps.state(paired.copy(developerOptions = false, serverUid = 2000)))
        assertEquals(NativeState.CONNECT, NativeApps.state(paired.copy(serverUid = 0)))
        assertEquals(NativeState.OLD_ANDROID, NativeApps.state(paired.copy(sdk = 30, serverUid = 2000)))
    }

    @Test fun pairingCodesAreSixDigits() {
        assertEquals("123456", NativeApps.pairingCode(" 123 456\n"))
        assertEquals("007007", NativeApps.pairingCode("007-007"))
        for (bad in listOf("", "12345", "1234567", "12345a", "١٢٣٤٥٦")) assertNull(bad, NativeApps.pairingCode(bad))
    }

    @Test fun theOnlyDebugCommandStartsNexusOwnHelper() {
        val token = "0123456789abcdef".repeat(2)
        val path = "/data/app/~~Ab_c-1==/com.nexus.visionos-x+y==/base.apk"
        val command = NativeApps.serverCommand(path, token, 0)
        assertTrue(command.startsWith("CLASSPATH='$path' setsid /system/bin/app_process "))
        assertTrue(command.contains(" ${NativeApps.SERVER_CLASS} $token 0 "))
        for ((p, t) in listOf("/a';reboot;'.apk" to token, "/a b.apk" to token, "relative.apk" to token,
            path to "short", path to "z".repeat(32), path to "a".repeat(31) + ";"))
            assertThrows(IllegalArgumentException::class.java) { NativeApps.serverCommand(p, t, 0) }
        assertThrows(IllegalArgumentException::class.java) { NativeApps.serverCommand(path, token, -1) }
    }

    @Test fun securityScreensAreProtectedFromInput() {
        for (name in listOf("com.android.settings", "com.google.android.permissioncontroller",
            "com.google.android.packageinstaller", "moe.shizuku.privileged.api", "com.nexus.visionos"))
            assertTrue(name, NativeApps.isProtected(name, "com.nexus.visionos"))
        assertFalse(NativeApps.isProtected("com.nexus.probetarget", "com.nexus.visionos"))
    }

    @Test fun nativeCoordinatesStayOnTheDisplay() {
        assertEquals(0f, NativeApps.pixel(-0.2f, 480), 0f)
        assertEquals(240f, NativeApps.pixel(0.5f, 480), 0f)
        assertEquals(479f, NativeApps.pixel(1f, 480), 0f)
        assertEquals(209, NativeApps.density(471, 760))
        assertEquals(120, NativeApps.density(200, 900)); assertEquals(320, NativeApps.density(1500, 1500))
    }

    @Test fun voiceAndAiCannotPressAnythingThatReachesAnotherApp() {
        for (region in listOf(Region.CONTENT, Region.BACK)) assertFalse(NativeApps.voiceMayPress(AppType.NATIVE, region, false))
        assertTrue(NativeApps.voiceMayPress(AppType.NATIVE, Region.CLOSE, true))
        assertFalse(NativeApps.voiceMayPress(AppType.NATIVE_APPS, Region.CONTENT, false))
        assertFalse(NativeApps.voiceMayPress(AppType.KEYBOARD, Region.CONTENT, true))
        assertTrue(NativeApps.voiceMayPress(AppType.KEYBOARD, Region.CONTENT, false))
        assertTrue(NativeApps.voiceMayPress(AppType.BROWSER, Region.CONTENT, true))
    }

    @Test fun installStatusesHavePlainOutcomes() {
        assertEquals(InstallOutcome.NEEDS_CONFIRMATION, installOutcome(-1))
        assertEquals(InstallOutcome.INSTALLED, installOutcome(0))
        assertEquals(InstallOutcome.CANCELLED, installOutcome(3))
        assertEquals(InstallOutcome.CONFLICT, installOutcome(5))
        assertEquals(InstallOutcome.FAILED, installOutcome(99))
    }

    @Test fun onlyNativeWindowsHaveABackControlAndTheyAreNotRestored() {
        val m = WindowManager()
        val native = m.open(AppType.NATIVE, 0f); val notes = m.open(AppType.NOTES, 0f)
        assertTrue(controlLayout(native).any { it.region == Region.BACK })
        assertFalse(controlLayout(notes).any { it.region == Region.BACK })
        assertEquals(listOf(AppType.NOTES), LayoutCodec.decode(LayoutCodec.encode(m.windows, 0f, 0f), 0f, 0f).map { it.app })
    }

    @Test fun setupResumesWhereItWasLeftAndKeepsEachState() {
        val first = Onboarding()
        assertFalse(first.started); assertEquals(SetupStep.WELCOME, first.resumeAt())
        first.visit(SetupStep.WELCOME); first.complete(SetupStep.WELCOME); first.visit(SetupStep.SPATIAL)
        val again = Onboarding(first.encode())
        assertEquals(SetupStep.SPATIAL, again.resumeAt())
        assertEquals(StepState.COMPLETED, again.state(SetupStep.WELCOME))
        assertEquals(StepState.IN_PROGRESS, again.state(SetupStep.SPATIAL))
        assertEquals(StepState.NOT_STARTED, again.state(SetupStep.DEVICE))
        assertTrue(again.skip(SetupStep.SPATIAL))
        assertEquals(StepState.SKIPPED, Onboarding(again.encode()).state(SetupStep.SPATIAL))
        assertEquals(SetupStep.DEVICE, again.after(SetupStep.SPATIAL))
    }

    @Test fun skippingSetupStillStopsAtPrivacy() {
        val setup = Onboarding()
        assertFalse(setup.skip(SetupStep.PRIVACY))
        setup.skipRest()
        assertEquals(SetupStep.PRIVACY, setup.resumeAt()); assertFalse(setup.finished)
        setup.complete(SetupStep.PRIVACY)
        assertTrue(setup.finished); assertNull(setup.after(SetupStep.PRIVACY))
    }

    @Test fun repeatingAStepNeverUndoesIt() {
        val setup = Onboarding()
        setup.complete(SetupStep.BASICS)
        setup.visit(SetupStep.BASICS); setup.skip(SetupStep.BASICS); setup.skipRest()
        assertEquals(StepState.COMPLETED, setup.state(SetupStep.BASICS))
        // A skipped step that is done later counts as completed.
        setup.complete(SetupStep.HANDS)
        assertEquals(StepState.COMPLETED, setup.state(SetupStep.HANDS))
    }

    @Test fun damagedSetupStateIsIgnored() {
        val setup = Onboarding("WELCOME:COMPLETED,NOPE:SKIPPED,SPATIAL:?,,DEVICE")
        assertEquals(SetupStep.SPATIAL, setup.resumeAt())
        assertEquals("WELCOME:COMPLETED", setup.encode())
    }

    @Test fun recentAppsAreNewestFirstOnceEachAndLimited() {
        var recent = emptyList<String>()
        (1..12).forEach { recent = AppKeys.remember(recent, AppKeys.android("com.example.a$it")) }
        assertEquals(AppKeys.MAX_RECENT, recent.size)
        recent = AppKeys.remember(recent, AppKeys.android("com.example.a10"))
        assertEquals("a:com.example.a10", recent.first()); assertEquals(recent.size, recent.distinct().size)
        assertEquals(recent, AppKeys.decode(AppKeys.encode(recent)))
        assertEquals(listOf("b:NOTES"), AppKeys.decode("b:NOTES,b:GONE,a:,x:y,b:NOTES"))
        val favourites = AppKeys.toggle(emptyList(), AppKeys.builtIn(AppType.NOTES))
        assertEquals(AppType.NOTES, AppKeys.appOf(favourites.single()))
        assertTrue(AppKeys.toggle(favourites, "b:NOTES").isEmpty())
        assertFalse(AppType.NATIVE in AppKeys.LISTED); assertTrue(AppType.BROWSER in AppKeys.LISTED)
    }

    @Test fun helpSearchForgivesCapitalsAndArabicSpellingVariants() {
        assertTrue(TextSearch.matches("", "anything"))
        assertTrue(TextSearch.matches("window MOVE", "Move a window", "Pinch the bar"))
        assertFalse(TextSearch.matches("window zoom", "Move a window"))
        assertTrue(TextSearch.matches("اعدادات", "الإعدادات"))
        assertTrue(TextSearch.matches("نافذه", "نَافِذَة"))
    }

    private fun quietController(manager: WindowManager, free: Boolean) = InteractionController(manager, object : InteractionListener {
        override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
        override fun onClosed(windowId: Int) {}
    }).apply { freeResize = free }

    private fun dragCorner(controller: InteractionController, window: SpatialWindow, region: Region, dx: Float, dy: Float) {
        val corner = controlLayout(window).first { it.region == region }
        fun aim(x: Float, y: Float) = Ray(Vec3(0f, 0f, 0f), window.point(x, y).normalized())
        controller.handle(1, PointerPhase.DOWN, aim(corner.x, corner.y))
        controller.handle(1, PointerPhase.MOVE, aim(corner.x + dx / 2, corner.y + dy / 2))
        controller.handle(1, PointerPhase.MOVE, aim(corner.x + dx, corner.y + dy))
        controller.handle(1, PointerPhase.UP, aim(corner.x + dx, corner.y + dy))
    }

    private fun assertSameSpot(a: Vec3, b: Vec3) = assertTrue("$a $b", (a - b).length < 0.002f)

    @Test fun eachLowerCornerResizesWithTheOppositeTopCornerPinned() {
        for (free in listOf(true, false)) for (side in listOf(1, -1)) {
            val manager = WindowManager()
            val window = manager.open(AppType.NOTES, 0.7f, 0.2f)
            val region = if (side > 0) Region.RESIZE else Region.RESIZE_LEFT
            dragCorner(quietController(manager, free), window, region, side * 0.2f, -0.15f)
            val after = manager.get(window.id)!!
            assertTrue("$free $side", after.w > window.w + 0.05f && after.h > window.h + 0.05f)
            assertSameSpot(window.point(-side * window.w / 2, window.h / 2), after.point(-side * after.w / 2, after.h / 2))
            // It slides without turning.
            assertEquals(window.yaw, after.yaw, 0f); assertEquals(window.pitch, after.pitch, 0f)
            if (free) {
                assertEquals(window.width + 0.2f, after.width, 0.01f); assertEquals(window.height + 0.15f, after.height, 0.01f)
            } else assertEquals(window.w / window.h, after.w / after.h, 1e-4f)
        }
    }

    @Test fun draggingACornerInwardMakesTheWindowSmaller() {
        val manager = WindowManager()
        val window = manager.open(AppType.BROWSER, 0f)
        dragCorner(quietController(manager, true), window, Region.RESIZE_LEFT, 0.3f, 0.1f)
        val after = manager.get(window.id)!!
        assertEquals(window.width - 0.3f, after.width, 0.01f); assertEquals(window.height - 0.1f, after.height, 0.01f)
        assertSameSpot(window.point(window.w / 2, window.h / 2), after.point(after.w / 2, after.h / 2))
    }

    @Test fun aResizedWindowIsSavedAndRegrabbedWhereItIs() {
        val manager = WindowManager()
        val window = manager.open(AppType.NOTES, 0f)
        val controller = quietController(manager, true)
        dragCorner(controller, window, Region.RESIZE, 0.4f, -0.2f)
        val resized = manager.get(window.id)!!
        val saved = LayoutCodec.decode(LayoutCodec.encode(manager.windows, 0f, 0f), 0f, 0f).single()
        assertSameSpot(resized.center, saved.center)
        // Grabbing it turns it to face the viewer without moving it.
        val bar = controlLayout(resized).first { it.region == Region.GRAB }
        controller.handle(2, PointerPhase.DOWN, Ray(Vec3(0f, 0f, 0f), resized.point(bar.x, bar.y).normalized()))
        val held = manager.get(window.id)!!
        assertSameSpot(resized.center, held.center); assertEquals(0f, held.nudge.length, 0f)
        controller.cancelAll()
        manager.arrange(0f)
        assertEquals(0f, manager.get(window.id)!!.nudge.length, 0f)
    }

    @Test fun apparentSizeCanFollowDistanceAndSwitchingItChangesNothingAtOnce() {
        val manager = WindowManager()
        val first = manager.open(AppType.NOTES, 0f)
        manager.keepApparentSize = true
        assertEquals(first.w, manager.get(first.id)!!.w, 1e-4f)
        val farther = manager.get(first.id)!!.copy(distance = first.distance * 1.5f)
        assertEquals(first.w * 1.5f, farther.w, 1e-4f)
        // The content keeps its own pixel shape: only the size in the room changes.
        assertEquals(first.width, farther.width, 0f)
        manager.replace(farther)
        val saved = LayoutCodec.decode(LayoutCodec.encode(manager.windows, 0f, 0f), 0f, 0f).single()
        assertEquals(farther.w, saved.w, 1e-3f)
        val restored = WindowManager().apply { keepApparentSize = true; restore(listOf(saved)) }.windows.single()
        assertEquals(farther.w, restored.w, 1e-3f)
        val fixed = WindowManager().apply { restore(listOf(saved)) }.windows.single()
        assertEquals(farther.w, fixed.w, 1e-3f); assertEquals(0f, fixed.sizeAt, 0f)
        manager.keepApparentSize = false
        assertEquals(farther.w, manager.get(first.id)!!.w, 1e-3f)
        // The growth has limits, so a window never fills the room or vanishes.
        assertEquals(SpatialWindow.MAX_FOLLOW, first.copy(sizeAt = 0.5f, distance = 3.5f).follow, 0f)
        assertEquals(SpatialWindow.MIN_FOLLOW, first.copy(sizeAt = 3.5f, distance = 0.9f).follow, 0f)
    }

    @Test fun reducedMotionPutsWindowsInPlaceAndOnlyFades() {
        val manager = WindowManager()
        val window = manager.open(AppType.NOTES, 0f)
        val animator = WindowAnimator()
        val first = animator.update(manager.windows, 0.016f, 0, reduceMotion = true).single()
        assertEquals(window.pitch, first.window.pitch, 0f); assertEquals(window.scale, first.window.scale, 0f)
        assertTrue(first.alpha in 0.01f..0.9f)
        manager.replace(window.copy(yaw = 1f, nudge = Vec3(0.3f, 0f, 0f)))
        val moved = animator.update(manager.windows, 0.016f, 0, reduceMotion = true).single()
        assertEquals(1f, moved.window.yaw, 1e-5f); assertEquals(0.3f, moved.window.nudge.x, 0f)
        // With motion on, the same move is eased.
        manager.replace(window)
        assertTrue(animator.update(manager.windows, 0.016f, 0).single().window.yaw > 0.5f)
    }

    private val shelfItems = listOf(
        LibraryItem("b:NOTES", "Notes", LibraryKind.NEXUS),
        LibraryItem("b:CLOCK", "Clock", LibraryKind.NEXUS),
        LibraryItem.web("Wiki", "https://example.org/wiki"),
        LibraryItem("a:com.example.maps", "خرائط المدينة", LibraryKind.ANDROID)
    )

    private fun names(shelf: LibraryShelf, query: String = "", favourites: List<String> = emptyList(), recent: List<String> = emptyList()) =
        HomeLibrary.show(shelf, query, shelfItems, favourites, recent).map { it.name }

    @Test fun libraryShelvesKeepFavouriteAndRecentOrderAndDropGoneApps() {
        val favourites = listOf("a:com.example.maps", "a:com.example.removed", "b:CLOCK")
        assertEquals(listOf("خرائط المدينة", "Clock"), names(LibraryShelf.FAVOURITES, favourites = favourites))
        assertEquals(listOf("خرائط المدينة", "Clock", "Notes", "Wiki"), names(LibraryShelf.ALL, favourites = favourites))
        assertEquals(listOf("Clock", "Notes"), names(LibraryShelf.RECENT, recent = listOf("b:CLOCK", "b:GONE", "b:NOTES")))
        assertEquals(listOf("Notes", "Clock"), names(LibraryShelf.NEXUS))
        assertEquals(listOf("Wiki"), names(LibraryShelf.WEB))
        assertEquals(listOf("خرائط المدينة"), names(LibraryShelf.ANDROID))
    }

    @Test fun librarySearchStaysInItsShelfAndFindsWebAddresses() {
        assertEquals(listOf("Wiki"), names(LibraryShelf.ALL, "example.org"))
        assertEquals(listOf("خرائط المدينة"), names(LibraryShelf.ALL, "خرايط".replace("ي", "ئ")))
        assertEquals(listOf("Clock"), names(LibraryShelf.NEXUS, "cl"))
        assertTrue(names(LibraryShelf.ANDROID, "notes").isEmpty())
        // An Android package name is not something a person types to find an app.
        assertTrue(names(LibraryShelf.ALL, "com.example.maps").isEmpty())
        assertFalse(shelfItems[2].canBeFavourite)
        assertEquals("https://example.org/wiki", shelfItems[2].address)
        assertNull(shelfItems[0].address)
        assertEquals("https://a.example", LibraryItem.web("  ", "https://a.example").name)
    }

    @Test fun microphoneStatusNamesWhoIsUsingIt() {
        assertEquals(MicUse.NOT_ALLOWED, MicUse.of(false, true, true, true, true))
        assertEquals(MicUse.OFF, MicUse.of(true, false, false, false, false))
        assertEquals(MicUse.VOICE_CONTROL, MicUse.of(true, true, false, true, false))
        assertEquals(MicUse.DICTATION, MicUse.of(true, false, true, false, false))
        assertEquals(MicUse.ASSISTANT, MicUse.of(true, false, false, true, false))
        assertEquals(MicUse.TEST, MicUse.of(true, false, false, false, true))
    }

    @Test fun exitNeedsASecondPressInTime() {
        val exit = SecondPress(4000)
        assertFalse(exit.press(1000))
        assertTrue(exit.armed(4999))
        assertFalse(exit.armed(5000))
        assertFalse(exit.press(6000)) // too late: it only asks again
        assertTrue(exit.press(6500))
        assertFalse(exit.armed(6600))
        assertFalse(exit.press(6700))
    }

    private fun reopened(saved: String): Pair<WindowManager, MutableMap<Int, String>> {
        val manager = WindowManager()
        manager.open(AppType.HOME, 0f)
        val apps = mutableMapOf<Int, String>()
        manager.restoreSession(LayoutCodec.decodeSession(saved, 0f, 0f)) { id, name -> apps[id] = name }
        return manager to apps
    }

    @Test fun aSessionComesBackWithItsOrderMinimizedWindowsAndAndroidApps() {
        val manager = WindowManager()
        val home = manager.open(AppType.HOME, 0f)
        val notes = manager.open(AppType.NOTES, 0.5f)
        val clock = manager.open(AppType.CLOCK, -0.5f)
        val first = manager.openAnother(AppType.NATIVE, 1f)
        val second = manager.openAnother(AppType.NATIVE, -1f)
        manager.minimize(clock.id)
        manager.focus(home.id)
        manager.focus(notes.id)
        val saved = LayoutCodec.encodeSession(
            manager.windows, 0f, 0f, mapOf(first.id to "com.example.one", second.id to "org.example.two_2")
        )
        val (back, apps) = reopened(saved)
        assertEquals(manager.windows.map { it.app }, back.windows.map { it.app })
        assertEquals(AppType.NOTES, back.focused!!.app)
        assertTrue(back.find(AppType.CLOCK)!!.minimized)
        val natives = back.windows.filter { it.app == AppType.NATIVE }
        assertEquals(listOf("com.example.one", "org.example.two_2"), natives.map { apps[it.id] })
        assertEquals(manager.get(first.id)!!.yaw, natives[0].yaw, 1e-4f)
        assertEquals(manager.get(second.id)!!.yaw, natives[1].yaw, 1e-4f)
    }

    @Test fun aClosedHomeStaysClosedAndAnEmptySessionLeavesHome() {
        val manager = WindowManager()
        manager.open(AppType.NOTES, 0f)
        val (back, _) = reopened(LayoutCodec.encodeSession(manager.windows, 0f, 0f))
        assertEquals(listOf(AppType.NOTES), back.windows.map { it.app })
        // Everything was closed last time: only the new Home is there, not older windows.
        val (empty, _) = reopened(LayoutCodec.encodeSession(emptyList(), 0f, 0f))
        assertEquals(listOf(AppType.HOME), empty.windows.map { it.app })
        // Windows that arrive late never close Home.
        val late = WindowManager().apply { open(AppType.HOME, 0f) }
        late.restoreSession(LayoutCodec.decodeSession("NOTES,0.0,0.0,1.7,1.0,false", 0f, 0f), wholeSession = false)
        assertEquals(listOf(AppType.HOME, AppType.NOTES), late.windows.map { it.app })
    }

    @Test fun savedSessionsRejectBadAndroidEntriesAndStillReadOldOnes() {
        val geometry = "0.0,0.0,1.7,1.0,false,0.6,1.0,0.0,false"
        assertTrue(LayoutCodec.decodeSession("NATIVE,$geometry", 0f, 0f).isEmpty())
        assertTrue(LayoutCodec.decodeSession("NATIVE,$geometry,not a package", 0f, 0f).isEmpty())
        assertTrue(LayoutCodec.decodeSession("NATIVE,$geometry,single", 0f, 0f).isEmpty())
        assertEquals("com.a.b", LayoutCodec.decodeSession("NATIVE,$geometry,com.a.b", 0f, 0f).single().packageName)
        // An Android window with no known package is not saved at all.
        val manager = WindowManager().apply { openAnother(AppType.NATIVE, 0f) }
        assertEquals("", LayoutCodec.encodeSession(manager.windows, 0f, 0f))
        // Saved by an earlier version, and workspaces, which never hold other apps.
        assertFalse(LayoutCodec.decodeSession("NOTES,0.1,0.0,1.7,1.0,false,0.9,0.65", 0f, 0f).single().window.minimized)
        assertTrue(LayoutCodec.decode("NATIVE,$geometry,com.a.b", 0f, 0f).isEmpty())
    }

    @Test fun openingAPhoneAppIsHeardButIsNotAVoiceCommand() {
        assertEquals("youtube", PhoneApps.request("Open YouTube"))
        assertEquals("you tube", PhoneApps.request("Nexus please open the you tube app"))
        assertEquals("whatsapp", PhoneApps.request("launch my WhatsApp please"))
        assertNull(PhoneApps.request("how do I open youtube"))
        assertNull(PhoneApps.request("open"))
        assertNull(PhoneApps.request("open the app"))
        assertNull(PhoneApps.request("open one two three four five six"))
        assertNull(PhoneApps.request("click youtube"))
        // Neither the AI model nor a shortcut can ask for another company's app.
        assertNull(VoiceCommands().parse("open youtube"))
        assertTrue(AiControl.parse("DO: open youtube").steps.isEmpty())
        // Nexus's own apps keep their meaning.
        assertEquals(VoiceCommand.Open(AppType.BROWSER), VoiceCommands().parse("open browser"))
    }

    @Test fun spokenAppNamesFindInstalledApps() {
        val apps = listOf(
            "com.google.android.youtube" to "YouTube", "com.google.android.apps.youtube.music" to "YouTube Music",
            "com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business",
            "com.google.android.apps.maps" to "Maps", "eg.example.bank" to "البنك الأهلي",
            "com.example.ab" to "AB Player", "com.example.cd" to "CD Player"
        )
        assertEquals(listOf("com.google.android.youtube"), PhoneApps.match("youtube", apps))
        assertEquals(listOf("com.google.android.youtube"), PhoneApps.match("you tube", apps))
        assertEquals(listOf("com.google.android.apps.youtube.music"), PhoneApps.match("youtube music", apps))
        assertEquals(listOf("com.google.android.apps.maps"), PhoneApps.match("google maps", apps))
        assertEquals(listOf("eg.example.bank"), PhoneApps.match("البنك الاهلي", apps))
        // Not exact: the person is offered what it could be.
        assertEquals(listOf("com.example.ab", "com.example.cd"), PhoneApps.match("player", apps))
        assertTrue(PhoneApps.match("netflix", apps).isEmpty())
        assertTrue(PhoneApps.match("a", apps).isEmpty())
        assertTrue(PhoneApps.match("", apps).isEmpty())
    }

    @Test fun aSilentCameraIsTriedAFewTimesThenGivenUp() {
        val recovery = CameraRecovery(listOf(500L, 2000L, 4000L), windowMs = 60_000L)
        assertEquals(500L, recovery.nextDelay(0))
        assertEquals(2000L, recovery.nextDelay(5_000))
        assertEquals(4000L, recovery.nextDelay(10_000))
        assertNull(recovery.nextDelay(20_000))
        // Long after the trouble, there are tries again.
        assertEquals(500L, recovery.nextDelay(100_000))
        recovery.reset()
        assertEquals(500L, recovery.nextDelay(100_001))
    }

    @Test fun theCameraCountsAsBackOnlyWithNewRecentPictures() {
        val attempt = CameraAttempt(startedAt = 1_000, framesBefore = 100)
        // A picture from before the attempt is never live, however many were counted.
        assertEquals(CameraAttempt.State.WAITING, attempt.state(1_200, 120, 900))
        assertEquals(CameraAttempt.State.WAITING, attempt.state(1_200, 101, 1_190))
        assertEquals(CameraAttempt.State.LIVE, attempt.state(1_500, 100 + CameraAttempt.LIVE_FRAMES, 1_490))
        // New pictures that stopped again do not count.
        assertEquals(CameraAttempt.State.WAITING, attempt.state(4_000, 120, 1_500))
        assertEquals(CameraAttempt.State.FAILED, attempt.state(1_000 + CameraAttempt.TIMEOUT_MS, 100, 900))
    }

    @Test fun aTiltedWindowTurnsAboutTheLineOfSight() {
        val flat = SpatialWindow(1, AppType.NOTES, 0f, 0f, 2f, 1f, 1f)
        val tilted = flat.copy(roll = SpatialWindow.MAX_ROLL)
        // Its middle and its facing stay put; a quarter turn swaps the sides.
        assertTrue((tilted.center - flat.center).length < 1e-4f)
        assertTrue((tilted.forward - flat.forward).length < 1e-4f)
        assertTrue((tilted.right - flat.up).length < 1e-3f)
        assertTrue((tilted.up + flat.right).length < 1e-3f)
        // A ray at what was the window's top-right corner now hits where the tilted window has its corner.
        val corner = tilted.point(0.4f, 0.3f)
        val ray = Ray(Vec3(0f, 0f, 0f), corner.normalized())
        val hit = hitTest(ray, tilted)
        assertEquals(Region.CONTENT, hit?.region)
        assertTrue(abs(hit!!.u - 0.9f) < 0.01f && abs(hit.v - 0.2f) < 0.01f)
        // Upright windows are unchanged.
        assertTrue((flat.right - Vec3(1f, 0f, 0f)).length < 1e-4f)
        assertEquals(VoiceCommand.Do(Act.TILT_LEFT), VoiceCommands().parse("tilt left"))
        assertEquals(VoiceCommand.Do(Act.LEVEL_WINDOW), VoiceCommands().parse("level window"))
    }

    @Test fun theTaskbarCanBeMovedButNeverClosed() {
        val m = WindowManager(); val c = InteractionController(m, Recorder())
        val dock = m.ensureDock(0f, -0.4f)
        // Dragging the handle under the bar moves it.
        val handle = controlLayout(dock).single()
        val grab = Ray(Vec3(0f, 0f, 0f), dock.point(handle.x, handle.y).normalized())
        assertEquals(Region.GRAB, m.pick(grab)?.region)
        c.handle(1, PointerPhase.DOWN, grab)
        c.handle(1, PointerPhase.MOVE, Ray(grab.origin, Quat.axisAngle(Vec3(0f, 1f, 0f), -0.5f).rotate(grab.direction)))
        c.handle(1, PointerPhase.UP, grab)
        assertTrue(abs(m.get(dock.id)!!.yaw - dock.yaw) > 0.3f)
        // Closing it, however it is asked, does nothing.
        m.close(dock.id)
        assertEquals(dock.id, m.find(AppType.DOCK)?.id)
        assertTrue(controlLayout(dock).none { it.region == Region.CLOSE || it.region == Region.MINIMIZE })
    }

    @Test fun theDockBringsBackMinimizedWindowsAndAClosedHome() {
        val windows = WindowManager()
        val home = windows.open(AppType.HOME, 0f)
        val notes = windows.open(AppType.NOTES, 0f)
        val dock = windows.ensureDock(0f, -0.4f)
        assertEquals(dock.id, windows.ensureDock(1f, 0f).id)
        // The dock is never the window in use, and is not saved.
        assertEquals(notes.id, windows.focused?.id)
        assertFalse(LayoutCodec.encodeSession(windows.windows, 0f, 0f).contains("DOCK"))
        // Only a handle to move it by: no close or minimize button.
        assertEquals(listOf(Region.GRAB), controlLayout(dock).map { it.region })
        assertEquals(listOf(notes.id), Dock.listed(windows.windows).map { it.id })

        windows.replace(windows.get(notes.id)!!.copy(yaw = 0f, pitch = 0f))
        Dock.press(windows, notes.id, 0f, 0f)
        assertTrue(windows.get(notes.id)!!.minimized)
        assertEquals(listOf(notes.id), Dock.listed(windows.windows).map { it.id })
        Dock.press(windows, notes.id, 0f, 0f)
        assertFalse(windows.get(notes.id)!!.minimized)
        assertEquals(notes.id, windows.focused?.id)
        // Looking elsewhere, the same press brings it to the viewer instead of minimizing it.
        Dock.press(windows, notes.id, 2f, 0f)
        assertFalse(windows.get(notes.id)!!.minimized)
        assertEquals(2f, windows.get(notes.id)!!.yaw, 0.001f)

        windows.close(home.id)
        Dock.pressHome(windows, 2f, 0f)
        assertEquals(AppType.HOME, windows.focused?.app)
        assertEquals(1, windows.windows.count { it.app == AppType.HOME })
    }

    @Test fun theDockStaysBelowWindowsAndFollowsOnlyABigTurn() {
        assertEquals(0f, Dock.follow(0f, 0.6f), 0f)
        assertEquals(1f, Dock.follow(0f, 1f), 0f)
        assertEquals(-0.36f, Dock.pitch(emptyList(), 0f, 0f), 0.001f)
        val tall = SpatialWindow(1, AppType.NATIVE, 0f, 0f, 1.45f, 0.62f, 1.0f)
        val below = Dock.pitch(listOf(tall), 0f, 0f)
        assertTrue(below < -0.36f)
        assertTrue(below >= -0.62f)
        // A window behind the viewer does not push it down.
        assertEquals(-0.36f, Dock.pitch(listOf(tall.copy(yaw = 3f)), 0f, 0f), 0.001f)
        assertEquals(1, Dock.pages(0))
        assertEquals(2, Dock.pages(Dock.PAGE + 1))
        assertEquals(Dock.width(Dock.PAGE + 1), Dock.width(40), 0f)
    }

    @Test fun pointerCommandsCanBeSpoken() {
        val parser = VoiceCommands()
        val spoken = mapOf(
            "click" to Act.CLICK, "double click" to Act.DOUBLE_CLICK, "long click" to Act.LONG_CLICK,
            "scroll down" to Act.SCROLL_DOWN, "scroll up" to Act.SCROLL_UP, "scroll left" to Act.SCROLL_LEFT,
            "Scroll right" to Act.SCROLL_RIGHT, "swipe left" to Act.SCROLL_RIGHT, "swipe up" to Act.SCROLL_DOWN,
            "again" to Act.AGAIN, "show desktop" to Act.SHOW_DESKTOP, "all apps" to Act.ALL_APPS,
            "show taskbar" to Act.SHOW_TASKBAR, "hide taskbar" to Act.HIDE_TASKBAR
        )
        for ((sentence, act) in spoken) assertEquals(sentence, VoiceCommand.Do(act), parser.parse(sentence))
        // No sentence belongs to two actions.
        val all = Act.entries.flatMap { act -> act.phrases.map { VoiceCommands.normalize(it) } }
        assertEquals(all.groupBy { it }.filter { it.value.size > 1 }.keys, emptySet<String>())
        // "click" followed by a name still presses that button.
        assertEquals(VoiceCommand.ClickLabel("notes"), parser.parse("click notes"))
    }

    @Test fun eachLensMovesAloneOrBothTogether() {
        val plain = HeadsetFit()
        val left = plain.moved(LensChoice.LEFT, 0.02f, 0.01f)
        assertEquals(0.02f, left.leftX, 1e-4f)
        assertEquals(0.01f, left.leftY, 1e-4f)
        assertEquals(0f, left.rightX, 1e-4f)
        val right = plain.moved(LensChoice.RIGHT, -0.02f, 0f)
        assertEquals(0f, right.leftX, 1e-4f)
        assertEquals(-0.02f, right.rightX, 1e-4f)
        val both = plain.moved(LensChoice.BOTH, 0.03f, -0.02f)
        assertEquals(both.leftX, both.rightX, 1e-4f)
        assertEquals(-0.02f, both.rightY, 1e-4f)
    }

    @Test fun apartMovesLensPicturesFromTheMiddleAndCloserBringsThemBack() {
        fun centre(fit: HeadsetFit, side: Int) = fit.eye(side, 2000, 1000).let { it.x + it.width / 2 }
        val plain = HeadsetFit(width = 0.8f)
        for (lens in LensChoice.entries) {
            val apart = plain.spread(lens, 0.05f)
            val leftMoved = centre(apart, 0) - centre(plain, 0)
            val rightMoved = centre(apart, 1) - centre(plain, 1)
            assertEquals(lens != LensChoice.RIGHT, leftMoved < 0)
            assertEquals(lens != LensChoice.LEFT, rightMoved > 0)
            if (lens == LensChoice.RIGHT) assertEquals(0, leftMoved)
            if (lens == LensChoice.LEFT) assertEquals(0, rightMoved)
            assertEquals(plain, apart.spread(lens, -0.05f).let { it.copy(gap = 0f, leftX = 0f, rightX = 0f) })
        }
        assertEquals(HeadsetFit.MAX_GAP, plain.spread(LensChoice.BOTH, 9f).gap, 1e-4f)
        assertEquals(-HeadsetFit.MAX_MOVE, plain.spread(LensChoice.LEFT, 9f).leftX, 1e-4f)
    }

    // ---- Listening caption ----

    @Test fun captionShowsPartWordsThenKeepsTheSentenceForAsLongAsAsked() {
        val caption = CaptionText()
        assertEquals("", caption.text(0))
        caption.hearing("open the")
        assertEquals("open the", caption.text(10))
        caption.hearing("")
        caption.finished("open the browser", 1000, 4000)
        assertEquals("open the browser", caption.text(4999))
        assertEquals("", caption.text(5000))
        caption.finished("scroll down", 6000, 0)
        assertEquals("", caption.text(6000))
        caption.finished("   ", 6000, 4000)
        assertEquals("", caption.text(6001))
    }

    @Test fun captionKeepsTheNewestWords() {
        assertEquals("short", Captions.tail("short", 20))
        val cut = Captions.tail("one two three four five six seven", 14)
        assertTrue(cut, cut.startsWith("…") && cut.endsWith("six seven") && cut.length <= 14)
        assertEquals(10, Captions.tail("abcdefghijklmnopqrstuvwxyz", 10).length)
    }

    @Test fun captionSitsInTheChosenCornerAndStaysInsideTheLensPicture() {
        val aspect = 1.1f
        for (spot in CaptionSpot.entries) for (zoom in listOf(0.7f, 1f, 1.3f)) for (k in listOf(0f, 0.22f, 0.6f)) for (inset in listOf(0f, 0.18f, 0.4f)) {
            val (x, y) = Captions.centre(aspect, 0.4f, 0.1f, spot, inset, k, zoom)
            assertTrue("$spot $zoom $k $inset: $x $y", abs(x) + 0.4f <= aspect + 1e-4f && abs(y) + 0.1f <= 1f + 1e-4f)
            when (spot) {
                CaptionSpot.BOTTOM_LEFT -> assertTrue(x < 0 && y < 0)
                CaptionSpot.BOTTOM_RIGHT -> assertTrue(x > 0 && y < 0)
                CaptionSpot.BOTTOM_CENTRE -> assertTrue(x == 0f && y < 0)
                CaptionSpot.TOP_LEFT -> assertTrue(x < 0 && y > 0)
            }
        }
        // Without a lens the corner lands exactly where it was asked for.
        val (x, y) = Captions.centre(aspect, 0.4f, 0.1f, CaptionSpot.BOTTOM_LEFT, 0.1f)
        assertEquals(-aspect * 0.9f + 0.4f, x, 1e-4f)
        assertEquals(-0.9f + 0.1f, y, 1e-4f)
        // A bigger inset moves it towards the middle.
        assertTrue(Captions.centre(aspect, 0.4f, 0.1f, CaptionSpot.BOTTOM_LEFT, 0.4f, 0.22f).first > Captions.centre(aspect, 0.4f, 0.1f, CaptionSpot.BOTTOM_LEFT, 0.1f, 0.22f).first)
    }

    // ---- Window lock ----

    @Test fun aLockedWindowCannotBeDraggedResizedOrTidiedButCanBeUsedAndClosed() {
        val manager = WindowManager()
        val id = manager.open(AppType.NOTES, 0f).id
        manager.replace(manager.get(id)!!.copy(locked = true))
        val before = manager.get(id)!!
        var refused = 0
        var closed = 0
        val controller = InteractionController(manager, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) { closed++ }
            override fun onLocked(windowId: Int) { refused++ }
        })
        fun at(x: Float, y: Float) = Ray(Vec3(0f, 0f, 0f), (before.center + before.right * x + before.up * y).normalized())
        for (control in controlLayout(before).filter { it.region !in listOf(Region.CLOSE, Region.MINIMIZE) }) {
            controller.handle(1, PointerPhase.DOWN, at(control.x, control.y))
            controller.handle(1, PointerPhase.MOVE, at(control.x + 0.4f, control.y + 0.3f))
            controller.handle(1, PointerPhase.UP, at(control.x, control.y))
        }
        assertEquals(before, manager.get(id))
        assertTrue(refused >= 4)
        manager.arrange(1.5f)
        manager.bringForward(id, 2f, 0.3f)
        manager.raise(id)
        assertEquals(before, manager.get(id))
        val close = controlLayout(before).first { it.region == Region.CLOSE }
        controller.handle(1, PointerPhase.DOWN, at(close.x, close.y))
        controller.handle(1, PointerPhase.UP, at(close.x, close.y))
        assertEquals(1, closed)
    }

    @Test fun lockingIsKeptInSavedSessions() {
        val manager = WindowManager()
        val id = manager.open(AppType.NOTES, 0.3f).id
        manager.replace(manager.get(id)!!.copy(locked = true, curved = true))
        manager.open(AppType.CALCULATOR, 0f)
        val saved = LayoutCodec.decodeSession(LayoutCodec.encodeSession(manager.windows, 0f, 0f), 0f, 0f)
        assertEquals(listOf(true, false), saved.map { it.window.locked })
        assertEquals(listOf(true, false), saved.map { it.window.curved })
        val again = WindowManager()
        again.restoreSession(saved)
        assertTrue(again.find(AppType.NOTES)!!.locked)
    }

    @Test fun lockAndUnlockAreSpokenCommandsAndAShortcutCanBeSharedKnowingly() {
        assertEquals(VoiceCommand.Do(Act.LOCK_WINDOW), VoiceCommands().parse("lock window"))
        assertEquals(VoiceCommand.Do(Act.UNLOCK_WINDOW), VoiceCommands().parse("unlock window"))
        val set = mapOf(InputButton.PAD_B to PoseAction.BACK, InputButton.MOUSE_RIGHT to PoseAction.BACK, InputButton.PAD_Y to PoseAction.HOME)
        assertEquals(listOf(InputButton.MOUSE_RIGHT), Shortcuts.alsoOn(PoseAction.BACK, set, InputButton.PAD_B))
        assertTrue(Shortcuts.alsoOn(PoseAction.NOTHING, mapOf(InputButton.PAD_X to PoseAction.NOTHING), InputButton.PAD_B).isEmpty())
        // The usual buttons do what they did before they could be changed.
        assertEquals(PoseAction.BACK, InputButton.MOUSE_RIGHT.usual)
        assertEquals(PoseAction.RECENTER, InputButton.PAD_START.usual)
    }

    // ---- Shortcut editor ----

    @Test fun switchedOffShortcutsAreKeptButNotHeard() {
        val entries = listOf(RoutineEntry("morning", listOf("open browser", "open weather")), RoutineEntry("quiet", listOf("mute"), enabled = false))
        val text = RoutineList.write(entries)
        assertEquals(entries, RoutineList.read(text))
        val book = RoutineBook.parse(text)
        assertTrue(book.problems.isEmpty())
        assertNotNull(book.find("morning"))
        assertNull(book.find("quiet"))
    }

    @Test fun theShortcutEditorRefusesNamesAndStepsThatWouldNotWork() {
        val others = listOf(RoutineEntry("morning", listOf("mute")))
        fun why(name: String, vararg steps: String) = RoutineList.problem(RoutineEntry(name, steps.toList()), others)?.kind
        assertNull(why("evening", "open browser", "mute"))
        assertEquals(RoutineBook.Kind.NAME_TAKEN, why("Morning", "mute"))
        assertEquals(RoutineBook.Kind.NAME_TAKEN, why("close this", "mute"))
        assertEquals(RoutineBook.Kind.UNKNOWN_STEP, why("evening", "make me a sandwich"))
        assertEquals(RoutineBook.Kind.FORMAT, why("evening"))
        assertEquals(RoutineBook.Kind.FORMAT, why("a=b", "mute"))
        assertEquals(RoutineBook.Kind.FORMAT, why("#hidden", "mute"))
        assertEquals(RoutineBook.Kind.FORMAT, why("evening", "mute; exit"))
    }

    // ---- Safe start, places ----

    @Test fun aStartThatNeverSettledMakesTheNextOneSafe() {
        val first = StartupGuard(0)
        assertFalse(first.safe)
        first.starting()
        val afterCrash = StartupGuard(first.failed)
        assertTrue(afterCrash.safe)
        afterCrash.starting()
        afterCrash.settled()
        assertFalse(StartupGuard(afterCrash.failed).safe)
    }

    @Test fun changingPlaceDipsToDarkAndSwapsWhileDark() {
        val fade = PlaceFade(700)
        assertEquals(0 to 0f, fade.update(0, 0))
        assertEquals(0, fade.update(2, 100).first)
        val middle = fade.update(2, 450)
        assertEquals(2, middle.first)
        assertTrue(middle.second > 0.9f)
        assertEquals(2 to 0f, fade.update(2, 900))
        assertEquals(3 to 0f, fade.update(3, 1000, instant = true))
    }

    @Test fun placeSoundsAreQuietDifferentAndJoinUpAtTheEnds() {
        val loops = (0..4).map { Ambience.loop(it, 8000, 2) }
        for (loop in loops) {
            assertEquals(16000, loop.size)
            val peak = loop.maxOf { abs(it.toInt()) }
            assertTrue("$peak", peak in 1000..9000)
            val usualStep = (1 until loop.size).maxOf { abs(loop[it] - loop[it - 1]) }
            assertTrue(abs(loop.first() - loop.last()) <= usualStep)
        }
        assertFalse(loops[0].contentEquals(loops[1]))
    }

    @Test fun findInPageIsNotAWebSearch() {
        val parser = VoiceCommands()
        assertEquals(VoiceCommand.Find("Cairo"), parser.parse("find in page Cairo"))
        assertEquals(VoiceCommand.Find("price"), parser.parse("find price"))
        assertEquals(VoiceCommand.Search("weather"), parser.parse("search for weather"))
        assertEquals(VoiceCommand.Do(Act.FIND_NEXT), parser.parse("find next"))
        assertEquals(VoiceCommand.Do(Act.SHOW_DOWNLOADS), parser.parse("show downloads"))
        assertFalse(AiControl.needsConfirmation(VoiceCommand.Find("a")))
    }

    @Test fun capitalisedAndDecoratedSpeechIsUnderstood() {
        val c = VoiceCommands()
        assertEquals(c.parse("go home"), c.parse("Go Home."))
        assertEquals(c.parse("close all"), c.parse("CLOSE ALL"))
        assertEquals(c.parse("open notes"), c.parse("Open\u00A0Notes"))
        assertEquals(c.parse("scroll down"), c.parse("\u200FScroll Down!"))
        assertEquals(VoiceCommand.Type("Hello World"), c.parse("Type Hello World"))
        assertEquals(VoiceCommand.Timer(5), c.parse("Set Timer For 5 Minutes"))
        assertEquals(VoiceCommands.normalize("Don\u2019t"), VoiceCommands.normalize("dont"))
    }

    @Test fun dwellClicksOnceAfterAStillLook() {
        val d = DwellClick(dwellMs = 1000)
        assertFalse(d.update("a", 0))
        var clicks = 0
        for (t in 100L..3000L step 100) if (d.update("a", t)) clicks++
        assertEquals(1, clicks)
        assertEquals(0f, d.progress, 0f)
    }

    @Test fun dwellStartsOverWhenTheLookMoves() {
        val d = DwellClick(dwellMs = 1000)
        d.update("a", 0)
        for (t in 100L..800L step 100) assertFalse(d.update("a", t))
        assertTrue(d.progress > 0.7f)
        assertFalse(d.update("b", 900))
        assertEquals(0f, d.progress, 0f)
        assertFalse(d.update(null, 1000))
        assertFalse(d.update(null, 5000))
        // Back on the first target: a full dwell again, and it clicks again.
        d.update("a", 5100)
        var fired = false
        for (t in 5200L..6200L step 100) fired = fired || d.update("a", t)
        assertTrue(fired)
    }

    @Test fun dwellIgnoresALongStall() {
        val d = DwellClick(dwellMs = 1000, maxStepMs = 250)
        d.update("a", 0)
        assertFalse(d.update("a", 10_000))
        assertEquals(0.25f, d.progress, 1e-4f)
        d.reset()
        assertEquals(0f, d.progress, 0f)
    }

    @Test fun aTapStopsTheDwellFromClickingTwice() {
        val d = DwellClick(dwellMs = 1000)
        d.update("a", 0)
        d.clicked("a")
        for (t in 100L..3000L step 100) assertFalse(d.update("a", t))
        d.update("b", 3100)
        var fired = false
        for (t in 3200L..4200L step 100) fired = fired || d.update("b", t)
        assertTrue(fired)
    }

    @Test fun thePinUnderAWindowAsksToLockIt() {
        val m = WindowManager()
        val pinned = mutableListOf<Int>()
        val c = InteractionController(m, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) {}
            override fun onLockButton(windowId: Int) { pinned += windowId }
        })
        val w = m.open(AppType.NOTES, 0f)
        val pin = controlLayout(w).first { it.region == Region.LOCK }
        val at = Ray(Vec3(0f, 0f, 0f), w.point(pin.x, pin.y).normalized())
        assertEquals(Region.LOCK, m.pick(at)?.region)
        c.handle(1, PointerPhase.DOWN, at); c.handle(1, PointerPhase.UP, at)
        assertEquals(listOf(w.id), pinned)
        // Even a locked window keeps its pin, so it can be freed again.
        m.replace(m.get(w.id)!!.copy(locked = true))
        c.handle(1, PointerPhase.DOWN, at); c.handle(1, PointerPhase.UP, at)
        assertEquals(listOf(w.id, w.id), pinned)
    }

    @Test fun lockedWindowsStayInTheRoomWhenTheViewIsRecentred() {
        val m = WindowManager()
        val locked = m.open(AppType.NOTES, 0.4f).let { m.replace(it.copy(locked = true)); m.get(it.id)!! }
        val free = m.open(AppType.CLOCK, 0.4f)
        val before = locked.point(0f, 0f)
        // Recentring while looking 1.2 rad to the side makes that direction yaw 0.
        val turn = 1.2f
        m.keepLockedThrough(turn)
        val after = m.get(locked.id)!!
        assertEquals(0.4f - turn, after.yaw, 1e-4f)
        // The same spot in the room, seen in the new frame: the old point turned by -turn.
        val c = cos(turn); val s = sin(turn)
        near(Vec3(before.x * c + before.z * s, before.y, before.z * c - before.x * s), after.point(0f, 0f))
        assertEquals(free.yaw, m.get(free.id)!!.yaw, 0f)
    }

    @Test fun theWindowInUseHasAnOrnamentOfShortcuts() {
        val m = WindowManager()
        val pressed = mutableListOf<Pair<Int, Region>>()
        val c = InteractionController(m, object : InteractionListener {
            override fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float) {}
            override fun onClosed(windowId: Int) {}
            override fun onOrnament(windowId: Int, region: Region) { pressed += windowId to region }
        })
        val back = m.open(AppType.NOTES, 0.9f)
        val front = m.open(AppType.CLOCK, -0.9f)
        assertEquals(front.id, m.focused?.id)
        for (region in listOf(Region.ORN_HOME, Region.ORN_HERE, Region.ORN_KEYBOARD, Region.ORN_VOICE)) {
            val b = ornamentLayout(m.get(front.id)!!, true).first { it.region == region }
            val at = Ray(Vec3(0f, 0f, 0f), m.get(front.id)!!.point(b.x, b.y).normalized())
            c.handle(1, PointerPhase.DOWN, at); c.handle(1, PointerPhase.UP, at)
        }
        assertEquals(listOf(Region.ORN_HOME, Region.ORN_HERE, Region.ORN_KEYBOARD, Region.ORN_VOICE), pressed.map { it.second })
        assertTrue(pressed.all { it.first == front.id })
        // A window not in use shows none, so nothing is hit where its ornament would be.
        val ghost = ornamentLayout(m.get(back.id)!!, true).first()
        assertNull(m.pick(Ray(Vec3(0f, 0f, 0f), m.get(back.id)!!.point(ghost.x, ghost.y).normalized()))?.region?.takeIf { it.isOrnament })
        // Home and the keyboard have none.
        assertTrue(ornamentLayout(m.open(AppType.HOME, 0f), true).isEmpty())
        assertTrue(ornamentLayout(m.open(AppType.KEYBOARD, 0f), true).isEmpty())
    }

    @Test fun ornamentsStayClearOfTheCornerAndEachOther() {
        for (app in AppType.entries.filter { it != AppType.DOCK }) for (scale in listOf(0.5f, 1f, 2.2f)) {
            val w = WindowManager().open(app, 0f).copy(scale = scale)
            val all = controlLayout(w, ornament = true)
            val (ornament, rest) = all.partition { it.region.isOrnament }
            for ((a, b) in ornament.sortedBy { it.y }.zipWithNext()) assertTrue(b.y - b.halfHeight - (a.y + a.halfHeight) >= ORNAMENT_GAP - 1e-4f)
            for (o in ornament) for (b in rest) assertTrue(
                "$app $scale ${o.region} ${b.region}",
                kotlin.math.abs(o.x - b.x) >= o.halfWidth + b.halfWidth + 0.025f || kotlin.math.abs(o.y - b.y) >= o.halfHeight + b.halfHeight + 0.025f
            )
            for (o in ornament) assertEquals(o.region, hitTest(Ray(Vec3(0f, 0f, 0f), w.point(o.x, o.y).normalized()), w, true)?.region)
        }
    }

    @Test fun thePinchRingClosesWithTheFingers() {
        assertEquals(0f, pinchCloseness(0.6f, 0.27f, 0.42f), 0f)
        assertEquals(0f, pinchCloseness(0.42f, 0.27f, 0.42f), 1e-5f)
        assertEquals(0.5f, pinchCloseness(0.345f, 0.27f, 0.42f), 1e-4f)
        assertEquals(1f, pinchCloseness(0.1f, 0.27f, 0.42f), 0f)
        assertEquals(1f, pinchCloseness(0.2f, 0.3f, 0.3f), 0f)
    }

    @Test fun cameraBrightnessTellsACoveredViewerFromADarkRoom() {
        assertEquals(CameraLight.UNKNOWN, cameraLight(-1f))
        assertEquals(CameraLight.COVERED, cameraLight(3f))
        assertEquals(CameraLight.DARK, cameraLight(25f))
        assertEquals(CameraLight.FINE, cameraLight(120f))
    }

    @Test fun aWindowNotInUseShowsOnlyItsBarAndCloseButton() {
        val m = WindowManager().apply { compactBars = true }
        val r = Recorder(); val c = InteractionController(m, r)
        val back = m.open(AppType.NOTES, 0.9f)
        val front = m.open(AppType.CLOCK, -0.9f)
        val compact = controlLayout(m.get(back.id)!!, compact = true).map { it.region }.toSet()
        assertEquals(setOf(Region.CLOSE, Region.GRAB, Region.RESIZE, Region.RESIZE_LEFT), compact)
        // Minimize is not there to hit on the window not in use, but is on the one in use.
        fun at(w: SpatialWindow, region: Region) = controlLayout(w).first { it.region == region }
            .let { Ray(Vec3(0f, 0f, 0f), w.point(it.x, it.y).normalized()) }
        assertNotEquals(Region.MINIMIZE, m.pick(at(m.get(back.id)!!, Region.MINIMIZE))?.region)
        assertEquals(Region.MINIMIZE, m.pick(at(m.get(front.id)!!, Region.MINIMIZE))?.region)
        // Its close button works in one press, although pressing brings the window into use.
        val close = at(m.get(back.id)!!, Region.CLOSE)
        c.handle(1, PointerPhase.DOWN, close); c.handle(1, PointerPhase.UP, close)
        assertNull(m.get(back.id)); assertEquals(listOf(back.id), r.closed)
    }

    @Test fun withoutTitleStripsTheSpaceAboveAWindowIsEmpty() {
        val m = WindowManager()
        val w = m.open(AppType.NOTES, 0f)
        val above = Ray(Vec3(0f, 0f, 0f), w.point(0f, w.h / 2 + SpatialWindow.BAR / 2).normalized())
        assertEquals(Region.TITLE, m.pick(above)?.region)
        m.titleStrips = false
        assertNull(m.pick(above))
        // The bar under the window still moves it.
        val bar = controlLayout(w).first { it.region == Region.GRAB }
        assertEquals(Region.GRAB, m.pick(Ray(Vec3(0f, 0f, 0f), w.point(bar.x, bar.y).normalized()))?.region)
    }

    @Test fun clipboardHistoryKeepsTheNewestTenOnce() {
        val h = ClipboardHistory(size = 3)
        h.add("a"); h.add("b"); h.add("  "); h.add(null); h.add("a"); h.add("c"); h.add("d")
        assertEquals(listOf("d", "c", "a"), h.entries)
        assertEquals("hello world", ClipboardHistory.label("  hello\n  world "))
        assertEquals(24, ClipboardHistory.label("x".repeat(40)).length)
        h.clear()
        assertTrue(h.entries.isEmpty())
    }

    @Test fun sitModeSpreadsWindowsAllAroundAndDriveModeCarriesThemAlong() {
        val wm = WindowManager()
        for (app in listOf(AppType.NOTES, AppType.BROWSER, AppType.CLOCK, AppType.TASKS, AppType.CALENDAR, AppType.WEATHER)) wm.open(app, 0f)
        wm.arrange(0f, around = true)
        val yaws = wm.windows.map { it.yaw }.sorted()
        assertTrue(yaws.last() - yaws.first() > 3f) // well beyond a row in front
        val before = wm.windows.map { it.center }
        wm.turnAll(0.5f)
        wm.windows.zip(before).forEach { (w, old) ->
            assertEquals(old.length, w.center.length, 1e-4f)
        }
        val first = wm.windows.first()
        assertEquals(kotlin.math.atan2(first.center.x, -first.center.z), first.yaw, 1e-4f)
        wm.turnAll(-0.5f)
        wm.windows.zip(before).forEach { (w, old) -> assertEquals(old.x, w.center.x, 1e-4f); assertEquals(old.z, w.center.z, 1e-4f) }
        assertEquals(VoiceCommand.Do(Act.DRIVE_MODE), VoiceCommands().parse("drive mode"))
        assertEquals(VoiceCommand.Do(Act.SIT_MODE), VoiceCommands().parse("sit mode"))
    }

    @Test fun appStoreSearchesItsShelfAndReadsFdroidReleases() {
        assertTrue(StoreCatalog.APPS.all { StoreCatalog.validPackage(it.packageName) })
        assertEquals(StoreCatalog.APPS.size, StoreCatalog.APPS.map { it.packageName }.toSet().size)
        assertEquals(listOf("org.videolan.vlc"), StoreCatalog.search("vlc").map { it.packageName })
        assertTrue(StoreCatalog.search("offline maps").size >= 2)
        assertTrue(StoreCatalog.search("", "Security").all { it.category == "Security" })
        val json = """{"packageName":"org.videolan.vlc","suggestedVersionCode":13050407,"packages":[
            {"versionName":"3.6.0 Beta 1","versionCode":13060100},{"versionName":"3.5.4","versionCode":13050407}]}"""
        val release = StoreCatalog.release(json)!!
        assertEquals("3.5.4", release.versionName)
        assertEquals("https://f-droid.org/repo/org.videolan.vlc_13050407.apk", release.apkUrl("org.videolan.vlc"))
        assertEquals(13060100L, StoreCatalog.release("""{"packages":[{"versionName":"a","versionCode":13060100}]}""")!!.versionCode)
        assertNull(StoreCatalog.release("{}"))
        assertFalse(StoreCatalog.validPackage("../evil"))
        assertFalse(StoreCatalog.validPackage("nodots"))
    }

    @Test fun windowsPinFlatOntoTheWallOrCeilingTheyFace() {
        // A wall 3 m ahead (normal pointing back at the viewer) and a ceiling 2.5 m up.
        val wall = RoomSurface(SurfaceKind.WALL, Vec3(0f, 0f, -3f), Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), 4f, 2.5f)
        val ceiling = RoomSurface(SurfaceKind.CEILING, Vec3(0f, 2.5f, 0f), Vec3(0f, -1f, 0f), Vec3(1f, 0f, 0f), 4f, 4f)
        val floor = RoomSurface(SurfaceKind.FLOOR, Vec3(0f, -1.5f, 0f), Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), 3f, 4f)
        val room = RoomMap(listOf(wall, ceiling, floor))
        assertEquals(12f, room.floorArea, 1e-4f)
        val ahead = SpatialWindow(1, AppType.NOTES, yaw = 0.1f, pitch = 0f, distance = 1.7f, width = 0.9f, height = 0.6f)
        val pinned = room.pin(ahead, Vec3(0f, 0f, 0f))!!
        assertTrue(pinned.locked)
        assertEquals(0f, pinned.yaw, 1e-4f) // turned square to the wall
        assertEquals(-3f + RoomMap.GAP, pinned.center.z, 1e-3f)
        val up = ahead.copy(pitch = 1.0f)
        val onCeiling = room.pin(up, Vec3(0f, 0f, 0f))!!
        assertEquals(2.5f - RoomMap.GAP, onCeiling.center.y, 0.05f)
        // Behind the viewer there is no wall: nothing changes.
        assertNull(room.pin(ahead.copy(yaw = 3.1f), Vec3(0f, 0f, 0f)))
        // Far to the side of the found part of the wall does not count either.
        assertNull(room.hit(Vec3(0f, 0f, 0f), direction(1.2f, 0f), setOf(SurfaceKind.WALL)))
    }

    @Test fun gravityPullsOnlyThe3dObjectsDown() {
        val world = Physics()
        val ball = world.add(BodyShape.SPHERE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        repeat(200) { world.step(1f / 60) }
        val landed = world.bodies.single()
        // It falls to the floor and rests on it.
        assertEquals(Physics.DEFAULT_FLOOR + ball.radius, landed.position.y, 1e-3f)
        assertEquals(0f, landed.velocity.y, 1e-4f)
        // With gravity off a body stays where it is put.
        world.gravity = false
        world.clear()
        val cube = world.add(BodyShape.CUBE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        repeat(120) { world.step(1f / 60) }
        assertEquals(cube.position.y, world.bodies.single().position.y, 1e-4f)
        assertEquals(VoiceCommand.Do(Act.GRAVITY_OFF), VoiceCommands().parse("gravity off"))
        assertEquals(VoiceCommand.Do(Act.GRAVITY_ON), VoiceCommands().parse("turn on gravity"))
    }

    @Test fun objectsLandOnTablesFromTheRoomScan() {
        val world = Physics()
        world.surfaces = listOf(RoomSurface(SurfaceKind.TABLE, Vec3(0f, -0.5f, -1f), Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), 1f, 1f))
        world.add(BodyShape.CUBE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f), distance = 1f)
        repeat(200) { world.step(1f / 60) }
        assertEquals(-0.5f + 0.11f, world.bodies.single().position.y, 1e-3f)
        // Off the table's edge it falls on to the floor.
        world.add(BodyShape.CUBE, Vec3(2f, 0f, 0f), Vec3(0f, 0f, -1f), distance = 1f)
        repeat(200) { world.step(1f / 60) }
        assertEquals(Physics.DEFAULT_FLOOR + 0.11f, world.bodies.last().position.y, 1e-3f)
    }

    @Test fun pinchGrabsAndThrowsAnObject() {
        val world = Physics()
        world.gravity = false
        val body = world.add(BodyShape.SPHERE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        val ahead = Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        // A window in front of the body takes the pinch instead.
        assertFalse(world.handle(1, PointerPhase.DOWN, ahead, 0.5f, 0))
        assertTrue(world.handle(1, PointerPhase.DOWN, ahead, 3f, 0))
        assertTrue(world.isHolding(1))
        assertTrue(world.bodies.single().held)
        // Moving the hand to the right carries it along, at the same distance.
        for (i in 1..6) world.handle(1, PointerPhase.MOVE, Ray(Vec3(0f, 0f, 0f), direction(i * 0.05f, 0f)), null, i * 20L)
        assertTrue(world.bodies.single().position.x > 0.2f)
        assertTrue(world.handle(1, PointerPhase.UP, ahead, null, 120))
        val thrown = world.bodies.single()
        assertFalse(thrown.held)
        assertTrue(thrown.velocity.x > 0.5f)
        assertEquals(body.id, thrown.id)
        // A miss leaves the pointer to the windows.
        assertFalse(world.handle(2, PointerPhase.DOWN, Ray(Vec3(0f, 0f, 0f), Vec3(0f, 1f, 0f)), null, 200))
    }

    @Test fun bodiesDoNotPassThroughEachOtherOrWalls() {
        val world = Physics()
        world.gravity = false
        world.surfaces = listOf(RoomSurface(SurfaceKind.WALL, Vec3(0f, 0f, -2f), Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), 4f, 3f))
        world.add(BodyShape.SPHERE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        world.add(BodyShape.SPHERE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        world.step(1f / 60)
        val (a, b) = world.bodies
        assertTrue((a.position - b.position).length >= a.radius + b.radius - 1e-3f)
        // Thrown at the wall, it stops in front of it.
        world.clear()
        world.add(BodyShape.SPHERE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        world.handle(1, PointerPhase.DOWN, Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f)), null, 0)
        world.handle(1, PointerPhase.MOVE, Ray(Vec3(0f, 0f, 0.3f), Vec3(0f, 0f, -1f)), null, 20)
        world.handle(1, PointerPhase.MOVE, Ray(Vec3(0f, 0f, -0.2f), Vec3(0f, 0f, -1f)), null, 60)
        world.handle(1, PointerPhase.UP, Ray(Vec3(0f, 0f, -0.2f), Vec3(0f, 0f, -1f)), null, 60)
        repeat(120) { world.step(1f / 60); assertTrue(world.bodies.single().position.z >= -2f + 0.12f - 1e-3f) }
    }

    @Test fun twoHandsScaleAndTurnAHologram() {
        val world = Physics()
        world.gravity = false
        val body = world.add(BodyShape.CUBE, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f), distance = 1f)
        val left = Ray(Vec3(0f, 0f, 0f), (body.position + Vec3(-0.05f, 0f, 0f)).normalized())
        val right = Ray(Vec3(0f, 0f, 0f), (body.position + Vec3(0.05f, 0f, 0f)).normalized())
        assertTrue(world.handle(1, PointerPhase.DOWN, left, null, 0))
        assertTrue(world.handle(2, PointerPhase.DOWN, right, null, 0))
        assertTrue(world.isTwoHanded(body.id))
        // Spreading the hands to twice the gap doubles the size.
        world.handle(1, PointerPhase.MOVE, Ray(Vec3(0f, 0f, 0f), (body.position + Vec3(-0.1f, 0f, 0f)).normalized()), null, 20)
        world.handle(2, PointerPhase.MOVE, Ray(Vec3(0f, 0f, 0f), (body.position + Vec3(0.1f, 0f, 0f)).normalized()), null, 20)
        assertEquals(body.size * 2, world.bodies.single().size, 0.03f)
        // One hand lets go: no throw, the other still holds it.
        assertTrue(world.handle(2, PointerPhase.UP, right, null, 40))
        assertFalse(world.isTwoHanded(body.id))
        assertTrue(world.isHolding(1))
        assertEquals(0f, world.bodies.single().velocity.length, 1e-4f)
    }

    @Test fun tasksBecomeRankedQuestsThatLevelYouUp() {
        assertEquals(Rank.E, Quests.rank("call mum"))
        assertEquals(Rank.S, Quests.rank("finish the quarterly project report for the team, urgent"))
        assertTrue(Quests.rank("prepare slides") > Quests.rank("buy milk"))
        assertEquals(Triple(1, 0, 60), Quests.level(0))
        assertEquals(Triple(2, 0, 120), Quests.level(60))
        assertEquals(Triple(3, 20, 180), Quests.level(200))
        assertEquals(VoiceCommand.Do(Act.SHOW_STATUS), VoiceCommands().parse("status"))
    }

    @Test fun operatorWorksInRoundsUntilDone() {
        val first = AiControl.parse("DO: open notes\nDO: type shopping list")
        assertEquals(2, first.steps.size)
        assertFalse(first.done)
        val last = AiControl.parse("SAY: Your notes are ready.\nDONE")
        assertTrue(last.done)
        assertEquals("Your notes are ready.", last.say)
        // Plain talk is only heard, and ends the task.
        assertTrue(AiControl.parse("Sure, I can help with that").done)
        val wm = WindowManager()
        wm.open(AppType.NOTES, 0f, 0f)
        val seen = AiControl.observation(2, wm.windows, wm.focused, "Milk\nEggs", listOf("open notes"))
        assertTrue("notes" in seen && "Milk" in seen && "Round 2" in seen)
        assertTrue("DONE" in AiControl.operatorPrompt(AppType.NOTES))
    }
}
