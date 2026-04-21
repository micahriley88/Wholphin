package com.github.damontecres.wholphin.ui.discover

import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.SeerrJellyfinMatch
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogParams

fun buildSeerrLibraryDialog(
    item: DiscoverItem,
    matches: List<SeerrJellyfinMatch>,
    onSelect: (SeerrJellyfinMatch) -> Unit,
): DialogParams =
    DialogParams(
        fromLongClick = false,
        title = item.title?.let { "Open \"$it\" from" } ?: "Choose library",
        items =
            matches.map { match ->
                DialogItem(
                    headlineContent = {
                        Text(match.libraryName.ifBlank { match.itemName ?: match.itemId.toString() })
                    },
                    supportingContent = {
                        val details =
                            listOfNotNull(match.itemName, match.productionYear?.toString())
                                .distinct()
                                .joinToString(" • ")
                        if (details.isNotBlank()) {
                            Text(details)
                        }
                    },
                    onClick = { onSelect(match) },
                )
            },
    )
