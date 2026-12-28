package me.onvo.domain.crew

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.people.Author

/**
 * People around one account who wear its small logo next to their name.
 * Whoever has Creator (or is a verified business) can lead a crew.
 */
data class Crew(
    val mayLead: Boolean = false,
    val verified: Boolean = false,
    val leads: Boolean = false,
    val crown: Boolean = false,
    val square: Boolean = false,
    val limit: Int = 50,
    val members: ImmutableList<Author> = persistentListOf(),
    val invites: ImmutableList<Author> = persistentListOf(),
    val home: Author? = null,
    val invitations: ImmutableList<Author> = persistentListOf(),
)

interface CrewRepository {
    suspend fun read(): AppResult<Crew, AppError>

    suspend fun set(
        crown: Boolean? = null,
        square: Boolean? = null,
    ): AppResult<Crew, AppError>

    suspend fun end(): EmptyResult<AppError>

    suspend fun invite(person: String): AppResult<Author, AppError>

    suspend fun remove(person: String): EmptyResult<AppError>

    suspend fun join(leader: String): EmptyResult<AppError>

    suspend fun leave(): EmptyResult<AppError>

    suspend fun decline(leader: String): EmptyResult<AppError>
}
