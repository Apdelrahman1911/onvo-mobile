import Foundation
import Security

/// Shared language code and small room thumbnails accessed by the app and its iOS extensions
/// via the shared Keychain access group (`me.onvo.ONVO.shared`), with graceful fallback when
/// running unsigned in simulator environments.
enum SharedStore {
    static var languageCode: String {
        get {
            data("language", of: .values)
                .map { String(decoding: $0, as: UTF8.self) }
                .flatMap { $0.isEmpty ? nil : $0 }
                ?? Locale.preferredLanguages.first?.split(separator: "-").first.map(String.init)
                ?? "en"
        }
        set { set(Data(newValue.utf8), for: "language", of: .values) }
    }

    enum Kind: String { case values = "me.onvo.shared", pictures = "me.onvo.shared.pictures" }

    static func data(_ name: String, of kind: Kind) -> Data? {
        if let found = read(name, of: kind, includeGroup: true) { return found }
        return read(name, of: kind, includeGroup: false)
    }

    private static func read(_ name: String, of kind: Kind, includeGroup: Bool) -> Data? {
        var found: CFTypeRef?
        let query = item(kind, name, includeGroup: includeGroup).merging([kSecReturnData: true, kSecMatchLimit: kSecMatchLimitOne]) { $1 }
        return SecItemCopyMatching(query as CFDictionary, &found) == errSecSuccess ? found as? Data : nil
    }

    @discardableResult
    static func set(_ data: Data, for name: String, of kind: Kind) -> Bool {
        let status = write(data, for: name, of: kind, includeGroup: true)
        if status == errSecMissingEntitlement {
            return write(data, for: name, of: kind, includeGroup: false) == errSecSuccess
        }
        return status == errSecSuccess
    }

    private static func write(_ data: Data, for name: String, of kind: Kind, includeGroup: Bool) -> OSStatus {
        let value: [CFString: Any] = [kSecValueData: data, kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let query = item(kind, name, includeGroup: includeGroup)
        let status = SecItemUpdate(query as CFDictionary, value as CFDictionary)
        guard status == errSecItemNotFound else { return status }
        return SecItemAdd(query.merging(value) { $1 } as CFDictionary, nil)
    }

    static func removeAll(_ kind: Kind) {
        SecItemDelete(item(kind, nil, includeGroup: true) as CFDictionary)
        SecItemDelete(item(kind, nil, includeGroup: false) as CFDictionary)
    }

    private static func item(_ kind: Kind, _ name: String?, includeGroup: Bool) -> [CFString: Any] {
        var dict: [CFString: Any] = [kSecClass: kSecClassGenericPassword, kSecAttrService: kind.rawValue]
        if let name { dict[kSecAttrAccount] = name }
        if includeGroup,
           let group = Bundle.main.object(forInfoDictionaryKey: "OnvoSharedGroup") as? String,
           !group.isEmpty, !group.contains("$(") {
            dict[kSecAttrAccessGroup] = group
        }
        return dict
    }
}

extension Bundle {
    /// The host app bundle, also when called from inside an `.appex` extension.
    static let onvo: Bundle = {
        guard Bundle.main.bundleURL.pathExtension == "appex" else { return .main }
        return Bundle(url: Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent()) ?? .main
    }()
}
