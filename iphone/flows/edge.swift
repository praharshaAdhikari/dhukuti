// Drags across the simulator's window with the mouse: edge <from> <to> <seconds>, in parts of the screen's width.
// Maestro's made-up touches never count as coming from the screen's edge, so going back by swiping needs this.
import AppKit
let a = CommandLine.arguments.dropFirst().map { Double($0)! }
let all = CGWindowListCopyWindowInfo([.optionOnScreenOnly], kCGNullWindowID) as! [[String: Any]]
let windows = all.filter { $0[kCGWindowOwnerName as String] as? String == "Simulator" && $0[kCGWindowLayer as String] as? Int == 0 }
    .compactMap { CGRect(dictionaryRepresentation: $0[kCGWindowBounds as String] as! CFDictionary) }
guard let w = windows.max(by: { $0.height < $1.height }) else { print("No simulator window"); exit(1) }
let y = w.maxY - w.width * 852 / 393 / 2   // the title is above the screen
func mouse(_ t: CGEventType, _ part: Double) { CGEvent(mouseEventSource: nil, mouseType: t, mouseCursorPosition: CGPoint(x: w.minX + 1 + part * (w.width - 2), y: y), mouseButton: .left)!.post(tap: .cghidEventTap) }
print("Window \(w), from \(a[0]) to \(a[1]), allowed to: \(CGPreflightPostEventAccess())")
mouse(.mouseMoved, a[0]); usleep(200_000); mouse(.leftMouseDown, a[0])
let steps = Int(a[2] * 60)
for i in 1...steps { usleep(16_000); mouse(.leftMouseDragged, a[0] + (a[1] - a[0]) * Double(i) / Double(steps)) }
mouse(.leftMouseUp, a[1]); usleep(100_000)
