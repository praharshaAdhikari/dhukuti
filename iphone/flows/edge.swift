// Drags across the simulator's window with the mouse: edge <start> <to> <seconds>.
// Starts that many points inside the window, as its very edge resizes it, and goes to that part of its width.
// Maestro's made-up touches never count as coming from the screen's edge, so going back by swiping needs this.
import AppKit
let a = CommandLine.arguments.dropFirst().map { Double($0)! }
let all = CGWindowListCopyWindowInfo([.optionOnScreenOnly], kCGNullWindowID) as! [[String: Any]]
let windows = all.filter { $0[kCGWindowOwnerName as String] as? String == "Simulator" && $0[kCGWindowLayer as String] as? Int == 0 }
    .compactMap { CGRect(dictionaryRepresentation: $0[kCGWindowBounds as String] as! CFDictionary) }
guard let w = windows.max(by: { $0.height < $1.height }) else { print("No simulator window"); exit(1) }
let y = w.maxY - w.width * 852 / 393 * 0.35   // the title is above the screen, and a Mac's own questions cover the middle
func mouse(_ t: CGEventType, _ x: Double) { CGEvent(mouseEventSource: nil, mouseType: t, mouseCursorPosition: CGPoint(x: w.minX + x, y: y), mouseButton: .left)!.post(tap: .cghidEventTap) }
let end = a[1] * w.width
print("Window \(w), from \(a[0]) to \(a[1]), allowed to: \(CGPreflightPostEventAccess())")
mouse(.mouseMoved, a[0]); usleep(200_000); mouse(.leftMouseDown, a[0])
let steps = Int(a[2] * 60)
for i in 1...steps { usleep(16_000); mouse(.leftMouseDragged, a[0] + (end - a[0]) * Double(i) / Double(steps)) }
mouse(.leftMouseUp, end); usleep(100_000)
