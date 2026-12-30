package np.dhukuti

/** Lets a screenshot script open any screen: am start --es screen trends */
fun demoScreen(i: android.content.Intent): String? = i.getStringExtra("screen")?.let {
    if (it != "syncdone") return@let it
    Sync.outcomes.putAll(mapOf(ESEWA to Outcome("2 new payments", true, 2), SID to Outcome("3 new payments", true, 3), NABIL to Outcome("Nothing new", true), GIME to Outcome("Sign-in timed out. Tap to try again", false)))
    "sync"
}
