@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package np.dhukuti

import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.ObjCObjectBase
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toCValues
import kotlinx.cinterop.useContents
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSStringFromClass
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.UIKit.*

/** What to show instead of saved payments. Only the simulator has any. */
internal expect fun sample(): Ledger?

fun main(args: Array<String>) {
    // Compose 1.13 measures a finger's speed against what's under it. In a panel being pulled down that moves too, so the pull
    // looks like one going up, and the panel springs back open. Its older way counts the movement. Drop this with Compose 1.14.
    ComposeFoundationFlags.isDraggableVelocityTrackerFixEnabled = false; ComposeFoundationFlags.isDragNodeOffsetDoubleCountingFixEnabled = false
    memScoped { autoreleasepool { UIApplicationMain(args.size + 1, (listOf("Dhukuti") + args).map { it.cstr.ptr }.toCValues(), null, NSStringFromClass(Delegate)); Unit } }
}

/** The folder is left out of iCloud backups: what you spend stays on this iPhone. */
private fun folder(): String {
    val f = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String + "/dhukuti"
    check(NSFileManager.defaultManager.createDirectoryAtPath(f, true, null, null)) { "can't make a folder to save in" }
    NSURL.fileURLWithPath(f, true).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    return f
}

/** Auto follows the iPhone. The keyboard and Apple's own screens change with it. */
internal fun look() { UIApplication.sharedApplication.delegate?.window?.overrideUserInterfaceStyle = listOf(UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified, UIUserInterfaceStyle.UIUserInterfaceStyleLight, UIUserInterfaceStyle.UIUserInterfaceStyleDark)[Store.look] }

// shortcut: starts the older way, without scenes, which building with Xcode 27 or later no longer allows; add a scene delegate then.
class Delegate @ObjCObjectBase.OverrideInit constructor() : UIResponder(), UIApplicationDelegateProtocol {
    companion object : UIResponderMeta(), UIApplicationDelegateProtocolMeta
    private var screen: UIWindow? = null
    override fun window() = screen
    override fun setWindow(window: UIWindow?) { screen = window }
    override fun application(application: UIApplication, didFinishLaunchingWithOptions: Map<Any?, *>?): Boolean {
        Store.open(FileDisk(folder() + "/dhukuti.txt"), if ("-real" in NSProcessInfo.processInfo.arguments) null else sample())
        screen = UIWindow(UIScreen.mainScreen.bounds).also { it.rootViewController = Root(); it.makeKeyAndVisible() }
        look()
        return true
    }
    override fun applicationDidBecomeActive(application: UIApplication) { resumed++ }
    /** A file shared to Dhukuti. */
    override fun application(app: UIApplication, openURL: NSURL, options: Map<Any?, *>): Boolean { if (openURL.fileURL) Import.shared += chosen(openURL); return openURL.fileURL }
}

/** Holds the screens, and does the two things Compose doesn't: the clock's colour, and going to the top when the clock is tapped. */
private class Root : UIViewController(null, null), UIScrollViewDelegateProtocol {
    private val app = ComposeUIViewController({ onFocusBehavior = OnFocusBehavior.DoNothing }) { App() }
    /** Behind the screens and never seen. An iPhone tells the one scrolling view it finds that the clock was tapped. */
    private val clock = UIScrollView()

    override fun viewDidLoad() {
        super.viewDidLoad()
        addChildViewController(app)
        clock.delegate = this; clock.accessibilityElementsHidden = true; clock.showsVerticalScrollIndicator = false; clock.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentNever
        view.addSubview(clock); view.addSubview(app.view)
        app.didMoveToParentViewController(this)
        MainScope().launch { var was = ""; while (true) { kotlinx.coroutines.delay(1000); val now = generateSequence<UIView>(view) { it.superview }.joinToString(" < ") { v -> NSStringFromClass(v.`class`()!!) + v.gestureRecognizers.orEmpty().map { val g = it as UIGestureRecognizer; NSStringFromClass(g.`class`()!!).takeLast(30) + " " + g.enabled } }; if (now != was) platform.Foundation.NSLog("BACK edges " + now.replace("%", "")); was = now } }
        MainScope().launch { snapshotFlow { darkText() }.collect { setNeedsStatusBarAppearanceUpdate() } }
    }
    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        app.view.setFrame(view.bounds); clock.setFrame(view.bounds)
        view.bounds.useContents { clock.setContentSize(CGSizeMake(size.width, size.height + 10)) }; clock.setContentOffset(CGPointMake(0.0, 5.0))
    }
    private fun darkText() = panels == 0 && (darkClocks > 0 || light)
    override fun preferredStatusBarStyle() = if (darkText()) UIStatusBarStyleDarkContent else UIStatusBarStyleLightContent
    override fun scrollViewShouldScrollToTop(scrollView: UIScrollView): Boolean { toTop++; return false }
}
