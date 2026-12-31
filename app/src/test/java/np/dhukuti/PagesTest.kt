package np.dhukuti

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesTest {
    private fun way(from: String, to: String, up: String = "home", into: String = up) = way(from, to) { above(it, up, into) }

    @Test fun pagesSlideTheRightWay() {
        assertEquals(Go.Push, way("home", "setup")); assertEquals(Go.Pop, way("setup", "home"))
        assertEquals(Go.Push, way("friends", "friend")); assertEquals(Go.Pop, way("friend", "friends"))
        assertEquals(Go.Push, way("import", "check")); assertEquals(Go.Pop, way("check", "home"))
        // Opened from Settings, so that is where it goes back to.
        assertEquals(Go.Push, way("setup", "import", "setup")); assertEquals(Go.Pop, way("import", "setup", "setup"))
        // Opened from Update accounts, which itself came from Home.
        assertEquals(Go.Push, way("sync", "import", into = "sync")); assertEquals(Go.Pop, way("import", "sync", into = "sync"))
        assertEquals("sync", above("import", "home", "sync")); assertEquals("home", above("sync", "home", "sync"))
    }

    @Test fun tabsOnlySwitch() {
        for (a in TABS) for (b in TABS) if (a != b) assertEquals(Go.Switch, way(a, b))
        assertEquals(Go.Switch, way("friend", "home"))
        val up = { p: String -> above(p, "home", "home") }
        assertEquals(1, side("home", "trends", up)); assertEquals(-1, side("activity", "friends", up))
        assertEquals("a friend's page is under Friends", 1, side("friend", "activity", up)); assertEquals(-1, side("friend", "trends", up))
    }

    /** An iPhone's tab comes back to the page it was on, which slides in like the tab itself. */
    @Test fun aTabThatKeptItsPageStillSwitches() {
        val up = { p: String -> above(p, "home", "home") }
        assertEquals(Go.Switch, way("home", "friend", true, up)); assertEquals(1, side("home", "friend", up)); assertEquals(Go.Switch, way("friend", "setup", true, up)); assertEquals(-1, side("friend", "setup", up))
        assertEquals(Go.Push, way("friends", "friend", true, up)); assertEquals(Go.Pop, way("friend", "friends", true, up)); assertEquals(Go.Pop, way("setup", "home", true, up))
    }

    @Test fun aSwipeTurnsTheTab() {
        assertEquals("a slow short pull", false, turns(0.3f, 0.2f)); assertEquals("past the middle", true, turns(0.5f, 0f))
        assertEquals("a quick flick", true, turns(0.1f, 3f)); assertEquals("flicked back again", false, turns(0.7f, -3f))
        assertEquals("nothing beyond the last tab", false, turns(0f, 5f))
    }

    @Test fun slowPhonesStopSliding() {
        fun slide(fps: Int) = Smooth.saw(fps / 2, 500_000_000)
        slide(20); slide(20); slide(60); slide(20); slide(20)
        assertEquals("one good slide starts the count again", true, Smooth.able)
        slide(20); assertEquals(false, Smooth.able)
        slide(60); assertEquals("stays off until the app restarts", false, Smooth.able)
    }

    @Test fun givesLessTheFurtherItsPulled() {
        assertEquals(0f, rubber(0f, 0.9f), 0f); assertEquals("touching the very edge", 0f, rubber(0.1f, 0f), 0f); assertEquals("the same both ways", -rubber(0.5f, 0.9f), rubber(-0.5f, 0.9f), 0f)
        for (room in listOf(0.2f, 0.5f, 0.9f)) {
            val steps = (0..10).map { rubber(room * it / 10, room) }.zipWithNext { a, b -> b - a }
            assertTrue("harder at every step", steps.zipWithNext().all { (a, b) -> b < a && b > 0 })
            assertTrue("all but stopped at the screen's edge", steps.last() < steps.first() / 10)
            assertEquals("and no further", rubber(room, room), rubber(room + 0.1f, room), 0f)
        }
        assertTrue(rubber(0.9f, 0.9f) in 0.1f..0.12f)
    }

    @Test fun theTopShrinksAndStops() {
        assertEquals(0.25f, fold(0f, -50f, 200), 0f); assertEquals(1f, fold(0.9f, -50f, 200), 0f)
        assertEquals(0.75f, fold(1f, 50f, 200), 0f); assertEquals(0f, fold(0.1f, 50f, 200), 0f)
        // Before it has been measured there is nothing to shrink.
        assertEquals(0.5f, fold(0.5f, -50f, 0), 0f)
    }

    @Test fun theTopNeverStaysHalfway() {
        assertEquals(0f, rest(0.4f, 0f), 0f); assertEquals(1f, rest(0.6f, 0f), 0f)
        assertEquals(1f, rest(0.1f, -500f), 0f); assertEquals(0f, rest(0.9f, 500f), 0f)
    }

    @Test fun someoneNewIsAskedOnlyWhatTheyNeed() {
        assertEquals("files, on an iPhone", listOf(Stage.Hello, Stage.Accounts, Stage.File), steps(true, true, true))
        assertEquals(listOf(Stage.Hello, Stage.Accounts, Stage.Way, Stage.File), steps(false, false, true))
        assertEquals("the permission comes first", Stage.Permission, steps(false, true, false).last()); assertEquals("and then an update", Stage.Update, steps(false, true, true).last())
        assertEquals("", names(emptyList())); assertEquals("Nabil", names(listOf("Nabil"))); assertEquals("eSewa and Nabil", names(listOf("eSewa", "Nabil"))); assertEquals("a, b and c", names(listOf("a", "b", "c")))
    }
}
