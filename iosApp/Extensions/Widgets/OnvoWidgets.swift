import SwiftUI
import WidgetKit

@main
struct OnvoWidgets: WidgetBundle {
    var body: some Widget {
        if #available(iOS 16.2, *) {
            RoomWidget()
        }
    }
}
