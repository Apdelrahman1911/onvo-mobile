import ImageIO
import Intents
import UIKit
import UniformTypeIdentifiers
import UserNotifications

/// Enriches incoming push notifications with Communication Notifications sender avatar (`INSendMessageIntent`)
/// and rich image attachments inside the Notification Service Extension.
struct PushAlert: Sendable {
    var load: @Sendable (URL) async -> Data? = PushAlert.fetch
    var languageCode = SharedStore.languageCode

    static let message = "message"
    private static let face = 192
    private static let image = 900

    func dress(_ original: UNNotificationContent) async -> UNNotificationContent {
        guard let extra = original.userInfo["onvo"] as? [String: Any],
              let content = original.mutableCopy() as? UNMutableNotificationContent else { return original }
        async let face = picture(extra["avatar"], side: Self.face)
        async let image = picture(extra["image"], side: Self.image)
        let attachments = (await image).flatMap(Self.attachment).map { [$0] } ?? []
        let group = extra["group"] as? String
        if group == nil, !content.subtitle.isEmpty {
            content.body = content.subtitle + "\n" + content.body
            content.subtitle = ""
        }
        let dressed = Self.from(content.title, face: await face, group: group, content)?.mutableCopy() as? UNMutableNotificationContent ?? content
        dressed.attachments = attachments
        return dressed
    }

    private static func from(_ name: String, face: Data?, group: String?, _ content: UNMutableNotificationContent) -> UNNotificationContent? {
        let id = content.userInfo["actor_id"] as? String ?? "guest"
        let picture = face.map(INImage.init(imageData:))
        let person = INPerson(
            personHandle: INPersonHandle(value: id, type: .unknown),
            nameComponents: nil,
            displayName: name,
            image: picture,
            contactIdentifier: nil,
            customIdentifier: id
        )
        let intent = INSendMessageIntent(
            recipients: nil,
            outgoingMessageType: .outgoingMessageText,
            content: content.body,
            speakableGroupName: group.map(INSpeakableString.init(spokenPhrase:)),
            conversationIdentifier: content.threadIdentifier,
            serviceName: nil,
            sender: person,
            attachments: nil
        )
        if group != nil, let picture { intent.setImage(picture, forParameterNamed: \.speakableGroupName) }
        if content.categoryIdentifier == message {
            let interaction = INInteraction(intent: intent, response: nil)
            interaction.direction = .incoming
            interaction.groupIdentifier = content.threadIdentifier
            interaction.donate(completion: nil)
        }
        return try? content.updating(from: intent)
    }

    private func picture(_ address: Any?, side: Int) async -> Data? {
        guard let url = (address as? String).flatMap(URL.init), let data = await load(url) else { return nil }
        return Self.small(data, side: side)
    }

    static func fetch(_ url: URL) async -> Data? {
        let settings = URLSessionConfiguration.ephemeral
        settings.timeoutIntervalForRequest = 8
        settings.timeoutIntervalForResource = 12
        guard let (data, answer) = try? await URLSession(configuration: settings).data(from: url),
              (answer as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return data
    }

    static func small(_ data: Data, side: Int) -> Data? {
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: side,
        ]
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        return UIImage(cgImage: image).jpegData(compressionQuality: 0.88)
    }

    private static func attachment(_ image: Data) -> UNNotificationAttachment? {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".jpg")
        guard (try? image.write(to: file)) != nil else { return nil }
        return try? UNNotificationAttachment(identifier: "image", url: file, options: [UNNotificationAttachmentOptionsTypeHintKey: UTType.jpeg.identifier])
    }
}
