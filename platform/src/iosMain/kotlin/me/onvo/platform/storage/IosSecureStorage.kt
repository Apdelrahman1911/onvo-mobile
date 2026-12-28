@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package me.onvo.platform.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecMissingEntitlement
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessGroup
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

internal const val SECURE_KEYCHAIN_SERVICE = "me.onvo.secure"

private fun sharedAccessGroup(): String? =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("OnvoSharedGroup") as? String)
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.contains("$(") }

class IosKeychainStorage(
    private val service: String = SECURE_KEYCHAIN_SERVICE,
    private val accessGroup: String? = sharedAccessGroup(),
) : SecureStorage {
    private fun baseEntries(
        key: String?,
        includeGroup: Boolean,
    ): List<CfEntry> =
        buildList {
            add(CfEntry.Raw(kSecClass, kSecClassGenericPassword))
            add(CfEntry.Obj(kSecAttrService, service))
            if (key != null) add(CfEntry.Obj(kSecAttrAccount, key))
            if (includeGroup && accessGroup != null) add(CfEntry.Obj(kSecAttrAccessGroup, accessGroup))
        }

    override fun putString(
        key: String,
        value: String,
    ) {
        val data = value.encodeToByteArray().toNSData()
        val status = putWithGroup(key, data, includeGroup = accessGroup != null)
        // Unsigned/simulator Linux builds may lack keychain-access-groups entitlement (-34018): fall back cleanly.
        if (status == errSecMissingEntitlement && accessGroup != null) {
            putWithGroup(key, data, includeGroup = false)
        }
    }

    private fun putWithGroup(
        key: String,
        data: NSData,
        includeGroup: Boolean,
    ): Int {
        val base = baseEntries(key, includeGroup)
        val probe = withCfDictionary(base) { query -> SecItemCopyMatching(query, null) }
        if (probe == errSecMissingEntitlement) return probe
        return if (probe == errSecSuccess) {
            val updateEntries =
                listOf(
                    CfEntry.Obj(kSecValueData, data),
                    CfEntry.Raw(kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly),
                )
            withCfDictionary(base) { query ->
                withCfDictionary(updateEntries) { attrs ->
                    SecItemUpdate(query, attrs)
                }
            }
        } else {
            val addEntries =
                base +
                    listOf(
                        CfEntry.Obj(kSecValueData, data),
                        CfEntry.Raw(kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly),
                    )
            withCfDictionary(addEntries) { attrs ->
                SecItemAdd(attrs, null)
            }
        }
    }

    override fun getString(key: String): String? =
        readKeychainString(service = service, account = key, accessGroup = accessGroup)
            ?: if (accessGroup != null) readKeychainString(service = service, account = key, accessGroup = null) else null

    override fun remove(key: String) {
        if (accessGroup != null) {
            withCfDictionary(baseEntries(key, includeGroup = true)) { SecItemDelete(it) }
        }
        withCfDictionary(baseEntries(key, includeGroup = false)) { SecItemDelete(it) }
    }

    override fun clear() {
        if (accessGroup != null) {
            withCfDictionary(baseEntries(key = null, includeGroup = true)) { SecItemDelete(it) }
        }
        withCfDictionary(baseEntries(key = null, includeGroup = false)) { SecItemDelete(it) }
    }

    override fun contains(key: String): Boolean {
        if (accessGroup != null) {
            val status = withCfDictionary(baseEntries(key, includeGroup = true)) { SecItemCopyMatching(it, null) }
            if (status == errSecSuccess) return true
        }
        return withCfDictionary(baseEntries(key, includeGroup = false)) { SecItemCopyMatching(it, null) == errSecSuccess }
    }
}

internal fun readKeychainString(
    service: String,
    account: String,
    accessGroup: String? = null,
): String? = memScoped {
    val resultPtr = alloc<CFTypeRefVar>()
    val entries =
        buildList {
            add(CfEntry.Raw(kSecClass, kSecClassGenericPassword))
            add(CfEntry.Obj(kSecAttrService, service))
            add(CfEntry.Obj(kSecAttrAccount, account))
            if (accessGroup != null) add(CfEntry.Obj(kSecAttrAccessGroup, accessGroup))
            add(CfEntry.Raw(kSecReturnData, kCFBooleanTrue))
            add(CfEntry.Raw(kSecMatchLimit, kSecMatchLimitOne))
        }
    val status = withCfDictionary(entries) { query -> SecItemCopyMatching(query, resultPtr.ptr) }
    if (status != errSecSuccess) return@memScoped null
    val data = CFBridgingRelease(resultPtr.value) as? NSData ?: return@memScoped null
    data.toByteArray().decodeToString()
}

private sealed interface CfEntry {
    val key: CFTypeRef?

    data class Raw(
        override val key: CFTypeRef?,
        val value: CFTypeRef?,
    ) : CfEntry

    data class Obj(
        override val key: CFTypeRef?,
        val value: Any,
    ) : CfEntry
}

private inline fun <T> withCfDictionary(
    entries: List<CfEntry>,
    block: (CFDictionaryRef?) -> T,
): T {
    val dict = CFDictionaryCreateMutable(null, entries.size.toLong(), null, null)
    val retained = mutableListOf<CFTypeRef>()
    try {
        for (entry in entries) {
            val key = entry.key ?: continue
            val cfVal: CFTypeRef? =
                when (entry) {
                    is CfEntry.Raw -> entry.value
                    is CfEntry.Obj -> CFBridgingRetain(entry.value)?.also { retained.add(it) }
                }
            if (cfVal != null) {
                CFDictionaryAddValue(dict, key, cfVal)
            }
        }
        return block(dict)
    } finally {
        retained.forEach { CFRelease(it) }
        if (dict != null) CFRelease(dict)
    }
}

private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return memScoped {
        NSData.create(bytes = allocArrayOf(this@toNSData), length = size.toULong())
    }
}

private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val out = ByteArray(len)
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return out
}

actual class SecureStorageFactory {
    actual fun create(): SecureStorage = IosKeychainStorage()
}
