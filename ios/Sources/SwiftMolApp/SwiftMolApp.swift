import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

@main
struct SwiftMolApp: App {
    var body: some Scene {
        WindowGroup {
            MainContentView()
                .preferredColorScheme(.dark)
        }
    }
}
