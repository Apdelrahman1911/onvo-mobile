import UserNotifications

/// Notification Service Extension dressing incoming ONVO pushes with sender avatars and attachments.
final class NotificationService: UNNotificationServiceExtension {
    private var show: ((UNNotificationContent) -> Void)?
    private var original: UNNotificationContent?
    private var work: Task<Void, Never>?

    override func didReceive(_ request: UNNotificationRequest, withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        show = contentHandler
        original = request.content
        work = Task { @MainActor [weak self] in
            let content = await PushAlert().dress(request.content)
            self?.finish(content)
        }
    }

    override func serviceExtensionTimeWillExpire() {
        work?.cancel()
        if let original { finish(original) }
    }

    private func finish(_ content: UNNotificationContent) {
        show?(content)
        show = nil
    }
}
