package me.onvo.data.crew

import kotlinx.collections.immutable.toImmutableList
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.data.api.Api
import me.onvo.data.api.JsonRow
import me.onvo.data.api.jsonBody
import me.onvo.data.people.author
import me.onvo.data.session.withNumber
import me.onvo.domain.crew.Crew
import me.onvo.domain.crew.CrewRepository
import me.onvo.domain.people.Author

class CrewRepositoryImpl(
    private val api: Api,
) : CrewRepository {
    override suspend fun read(): AppResult<Crew, AppError> = api.get("crew") { it.crew() }

    override suspend fun set(
        crown: Boolean?,
        square: Boolean?,
    ): AppResult<Crew, AppError> = api.put("crew", jsonBody("crown" to crown, "square" to square)) { it.crew() }

    override suspend fun end(): EmptyResult<AppError> = api.delete("crew")

    override suspend fun invite(person: String): AppResult<Author, AppError> =
        api.post("crew/invites", jsonBody("user" to person)) { it.author() }

    override suspend fun remove(person: String): EmptyResult<AppError> = api.delete("crew/people/$person")

    override suspend fun join(leader: String): EmptyResult<AppError> = withNumber(leader) { id ->
        api.put("crew/membership", jsonBody("owner_id" to id))
    }

    override suspend fun leave(): EmptyResult<AppError> = api.delete("crew/membership")

    override suspend fun decline(leader: String): EmptyResult<AppError> = api.delete("crew/invitations/$leader")
}

internal fun JsonRow.crew(): Crew = Crew(
    mayLead = flag("may_lead", or = false),
    verified = flag("verified", or = false),
    leads = flag("leads", or = false),
    crown = flag("crown", or = false),
    square = flag("square", or = false),
    limit = int("limit") ?: 50,
    members = list("members") { it.author() }.toImmutableList(),
    invites = list("invites") { it.author() }.toImmutableList(),
    home = row("home")?.author(),
    invitations = list("invitations") { it.author() }.toImmutableList(),
)
