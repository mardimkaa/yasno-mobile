package ru.yasno.app.data.local

import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.common.Contact
import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.sno.Sno

private val snoCacheAssetUrlResolver = ServerAssetUrlResolver()

fun Sno.toEntity(): SnoCacheEntity =
    SnoCacheEntity(
        id = id,
        name = name,
        description = description,
        university = university,
        headName = headName,
        membersCount = membersCount,
        eventsCount = eventsCount,
        avatarUrl = avatarUrl.takeIf { it.isNotBlank() }?.let(snoCacheAssetUrlResolver::toPortableUploadReference).orEmpty(),
        category = category,
        tagsJson = tags.joinToString(","),
        createdAt = createdAt,
        email = email,
        phone = phone,
        socialLinksJson = socialLinks.joinToString(";") { "${it.type}|${it.url}" },
        contactsJson = contacts.joinToString(";") { "${it.name}|${it.role}" },
        announcementsJson = announcements.joinToString("|||"),
        memberNamesJson = memberNames.joinToString(","),
    )

fun SnoCacheEntity.toSno(): Sno =
    Sno(
        id = id,
        name = name,
        description = description,
        university = university,
        headName = headName,
        membersCount = membersCount,
        eventsCount = eventsCount,
        avatarUrl = snoCacheAssetUrlResolver.toDisplayUrl(avatarUrl),
        category = category,
        tags = if (tagsJson.isBlank()) emptyList() else tagsJson.split(","),
        createdAt = createdAt,
        email = email,
        phone = phone,
        socialLinks =
            if (socialLinksJson.isBlank()) {
                emptyList()
            } else {
                socialLinksJson.split(";").mapNotNull {
                    val parts = it.split("|", limit = 2)
                    if (parts.size == 2) SocialLink(parts[0], parts[1]) else null
                }
            },
        contacts =
            if (contactsJson.isBlank()) {
                emptyList()
            } else {
                contactsJson.split(";").mapNotNull {
                    val parts = it.split("|", limit = 2)
                    if (parts.size == 2) Contact(parts[0], parts[1]) else null
                }
            },
        announcements = if (announcementsJson.isBlank()) emptyList() else announcementsJson.split("|||"),
        memberNames = if (memberNamesJson.isBlank()) emptyList() else memberNamesJson.split(","),
    )
