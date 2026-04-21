package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.nav.Destination
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.util.UUID
import javax.inject.Inject

class SeerrJellyfinMatchResolver
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) {
        suspend fun findMatches(item: DiscoverItem): List<SeerrJellyfinMatch> {
            val user = serverRepository.currentUser.value ?: return emptyList()
            val itemType = item.type.baseItemKind ?: return emptyList()
            val title = item.title?.takeIf { it.isNotBlank() }
            val libraries =
                api.userViewsApi
                    .getUserViews(userId = user.id)
                    .content.items
                    .filter { it.collectionType in item.type.targetCollectionTypes }

            val matches =
                libraries
                    .mapNotNull { library ->
                        val matchingCandidate =
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        parentId = library.id,
                                        recursive = true,
                                        searchTerm = title,
                                        includeItemTypes = listOf(itemType),
                                        fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.PARENT_ID),
                                        limit = 25,
                                    ),
                                ).content.items
                                .firstOrNull { candidate -> matchesDiscoverItem(candidate, item) }

                        matchingCandidate?.id?.let { itemId ->
                            SeerrJellyfinMatch(
                                itemId = itemId,
                                itemType = itemType,
                                libraryId = library.id,
                                libraryName = library.name ?: itemId.toString(),
                                itemName = matchingCandidate.name,
                                productionYear = matchingCandidate.productionYear,
                            )
                        }
                    }.distinctBy { it.itemId }

            if (matches.isNotEmpty()) {
                return matches
            }

            val jellyfinItemId = item.jellyfinItemId ?: return emptyList()
            val resolvedItem = api.userLibraryApi.getItem(itemId = jellyfinItemId).content
            return listOf(
                SeerrJellyfinMatch(
                    itemId = jellyfinItemId,
                    itemType = itemType,
                    libraryId = resolvedItem.parentId,
                    libraryName =
                        libraries
                            .firstOrNull { it.id == resolvedItem.parentId }
                            ?.name ?: resolvedItem.parentId?.toString() ?: jellyfinItemId.toString(),
                    itemName = resolvedItem.name,
                    productionYear = resolvedItem.productionYear,
                ),
            )
        }

        private fun matchesDiscoverItem(
            candidate: BaseItemDto,
            item: DiscoverItem,
        ): Boolean {
            if (candidate.id == item.jellyfinItemId) {
                return true
            }

            val providerTmdbId = candidate.providerIds?.get("Tmdb")
            if (providerTmdbId == item.id.toString()) {
                return true
            }

            val candidateTitle = candidate.name?.normalizedForComparison
            val itemTitle = item.title?.normalizedForComparison
            return candidateTitle != null &&
                itemTitle != null &&
                candidateTitle == itemTitle &&
                (item.releaseDate?.year == null || candidate.productionYear == item.releaseDate.year)
        }
    }

private val SeerrItemType.targetCollectionTypes: Set<CollectionType?>
    get() =
        when (this) {
            SeerrItemType.MOVIE -> setOf(CollectionType.MOVIES, null)
            SeerrItemType.TV -> setOf(CollectionType.TVSHOWS, null)
            else -> emptySet()
        }

private val String.normalizedForComparison: String
    get() =
        lowercase()
            .replace(Regex("[^a-z0-9]"), "")

data class SeerrJellyfinMatch(
    val itemId: UUID,
    val itemType: BaseItemKind,
    val libraryId: UUID?,
    val libraryName: String,
    val itemName: String?,
    val productionYear: Int?,
) {
    val destination: Destination.MediaItem
        get() = Destination.MediaItem(itemId = itemId, type = itemType)
}
