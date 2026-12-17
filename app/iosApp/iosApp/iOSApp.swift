import SwiftUI
import Shared

@main
struct iOSApp: App {

    init() {
        StartRunionIosKt.startRunionIos()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
