package me.onvo.domain.auth

/**
 * Password hashing strategy — DECISIONS.md B.1.
 * Production impl uses MD5 for backend compat. Swappable to `NoOpPasswordHasher`
 * when the backend stops requiring client-side hashing.
 */
interface PasswordHasher {
    fun hash(plaintext: String): String
}
