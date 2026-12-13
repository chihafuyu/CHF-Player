package com.chfplayer.app.data.repository

import com.chfplayer.app.data.remote.AnimeDetailsDto
import com.chfplayer.app.data.remote.DetailsDto
import com.chfplayer.app.data.remote.FramexClient
import com.chfplayer.app.data.remote.HomeDto
import com.chfplayer.app.data.remote.MediaDto
import com.chfplayer.app.data.remote.RailDto
import com.chfplayer.app.data.remote.StreamDto
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromString

// ---- UI models -------------------------------------------------------------

data class MediaUi(
    val id: String,
    val title: String,
    val type: String,
    val poster: String?,
    val backdrop: String?,
    val rating: String?,
    val year: String?,
    val overview: String?,
)

data class RailUi(
    val key: String,
    val title: String,
    val items: List<MediaUi>,
)

data class HomeData(
    val heroes: List<MediaUi>,
    val rails: List<RailUi>,
)

data class CastUi(
    val name: String,
    val character: String?,
    val profile: String?,
)

data class SeasonUi(
    val number: Int,
    val title: String,
    val episodeCount: Int,
)

data class DetailUi(
    val title: String,
    val type: String,
    val overview: String?,
    val poster: String?,
    val backdrop: String?,
    val rating: String?,
    val year: String?,
    val releaseDate: String?,
    val runtimeText: String?,
    val genres: List<String>,
    val cast: List<CastUi>,
    val seasons: List<SeasonUi>,
    val similar: List<MediaUi>,
)

data class SearchPage(
    val items: List<MediaUi>,
    val totalPages: Int,
)

data class SourceUi(
    val url: String,
    val label: String,
    val quality: String?,
    val headers: Map<String, String>,
)

data class SubtitleUi(
    val code: String,
    val label: String,
    val url: String,
)

data class StreamData(
    val provider: String,
    val sources: List<SourceUi>,
    val subtitles: List<SubtitleUi>,
    val alternates: List<String>,
)

// ---- Repository ------------------------------------------------------------

class MediaRepository(
    private val client: FramexClient,
) {
    @Volatile
    var cachedHome: HomeData? = null
        private set

    suspend fun home(forceRefresh: Boolean = false): HomeData {
        cachedHome?.let { if (!forceRefresh) return it }
        val dto = client.get("/api/home") { client.json.decodeFromString<HomeDto>(it) }
        val data = dto.toHomeData()
        cachedHome = data
        return data
    }

    suspend fun details(item: MediaUi): DetailUi =
        if (item.type == "anime") {
            val dto =
                client.get(
                    "/api/details",
                    anime = true,
                    params = listOf("id" to item.id),
                ) { client.json.decodeFromString<AnimeDetailsDto>(it) }
            dto.toDetailUi(item)
        } else {
            val dto =
                client.get(
                    "/api/details",
                    params = listOf("id" to item.id, "type" to item.type),
                ) {
                    client.json.decodeFromString<DetailsDto>(it)
                }
            dto.toDetailUi(item)
        }

    /** type: movie | tv | anime. Anime ignores [type] semantics and uses the anime index. */
    suspend fun search(
        query: String,
        type: String,
        page: Int,
    ): SearchPage =
        if (type == "anime") {
            val dto =
                client.get(
                    "/api/search",
                    anime = true,
                    params =
                        listOf(
                            "q" to query,
                            "page" to page.toString(),
                            "per_page" to "20",
                        ),
                ) { client.json.decodeFromString<RailDto>(it) }
            SearchPage(
                items = dto.results.mapNotNull { it.toUi("anime") },
                totalPages = dto.totalPages ?: 1,
            )
        } else {
            val dto =
                client.get(
                    "/api/search",
                    params =
                        listOf(
                            "q" to query,
                            "type" to type,
                            "page" to page.toString(),
                        ),
                ) { client.json.decodeFromString<RailDto>(it) }
            SearchPage(
                items = dto.results.mapNotNull { it.toUi(type) },
                totalPages = dto.totalPages ?: 1,
            )
        }

    suspend fun stream(
        id: String,
        type: String,
        season: Int = 0,
        episode: Int = 0,
        provider: String? = null,
        preferredSubtitleLanguage: String? = null,
        tryAlternatesForSubtitle: Boolean = false,
    ): StreamData {
        if (type == "anime") {
            val dto =
                client.get(
                    "/api/stream",
                    anime = true,
                    params =
                        listOf(
                            "id" to id,
                            "episode" to episode.coerceAtLeast(1).toString(),
                        ),
                ) { client.json.decodeFromString<StreamDto>(it) }
            return dto.toStreamData()
        }

        suspend fun fetch(p: String?): StreamData {
            val params =
                buildList {
                    add("id" to id)
                    add("type" to type)
                    if (season > 0) add("season" to season.toString())
                    if (episode > 0) add("episode" to episode.toString())
                    if (p != null) add("provider" to p)
                }
            return client
                .get("/api/stream", params = params) {
                    client.json.decodeFromString<StreamDto>(it)
                }.toStreamData()
        }

        val first = fetch(provider)
        // An explicitly chosen provider is always honored as-is.
        if (provider != null) return first

        val pref = preferredSubtitleLanguage?.takeIf { it.isNotBlank() }
        var fallback: StreamData? = if (first.sources.isNotEmpty()) first else null

        if (pref != null && tryAlternatesForSubtitle) {
            if (fallback?.hasSubtitleLanguage(pref) == true) return fallback
            // Default provider has no usable source or lacks the preferred
            // subtitle: walk alternates until one matches.
            for (alt in first.alternates) {
                try {
                    val candidate = fetch(alt)
                    if (candidate.sources.isEmpty()) continue
                    if (candidate.hasSubtitleLanguage(pref)) return candidate
                    if (fallback == null ||
                        (fallback.subtitles.isEmpty() && candidate.subtitles.isNotEmpty())
                    ) {
                        fallback = candidate
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Try the next alternate.
                }
            }
            return fallback ?: first
        }

        if (fallback != null) return fallback
        // No sources yet: walk alternates for any playable source.
        for (alt in first.alternates) {
            try {
                val candidate = fetch(alt)
                if (candidate.sources.isNotEmpty()) return candidate
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try the next alternate.
            }
        }
        return first
    }
}

// ---- Mapping ---------------------------------------------------------------

fun MediaDto.toUi(fallbackType: String = "movie"): MediaUi? {
    val safeId = id?.takeIf { it.isNotBlank() } ?: return null
    val safeTitle = title?.takeIf { it.isNotBlank() } ?: return null
    return MediaUi(
        id = safeId,
        title = safeTitle,
        type = type?.takeIf { it.isNotBlank() } ?: fallbackType,
        poster = posterUrl,
        backdrop = backdrop ?: posterUrl,
        rating = rating,
        year = year,
        overview = description,
    )
}

private fun HomeDto.toHomeData(): HomeData {
    val rails = rails

    fun rail(
        key: String,
        title: String,
        dto: RailDto?,
    ): RailUi? {
        val items = dto?.results.orEmpty().mapNotNull { it.toUi() }
        return if (items.isEmpty()) null else RailUi(key, title, items)
    }
    val railList =
        listOfNotNull(
            rail("trending_movies", "Trending Movies", rails?.trending_movies),
            rail("popular_movies", "Popular Movies", rails?.popular_movies),
            rail("popular_tv", "Popular TV", rails?.popular_tv),
            rail("popular_anime", "Popular Anime", rails?.popular_anime),
            rail("new_releases", "New Releases", rails?.new_releases),
            rail("action_movies", "Action Movies", rails?.action_movies),
            rail("scifi_movies", "Sci-Fi Movies", rails?.scifi_movies),
            rail("thriller_movies", "Thriller Movies", rails?.thriller_movies),
            rail("comedy_movies", "Comedy Movies", rails?.comedy_movies),
        )
    val heroes =
        buildList {
            hero?.toUi()?.let { add(it) }
            rails
                ?.trending_movies
                ?.results
                .orEmpty()
                .take(8)
                .mapNotNull { it.toUi() }
                .filter { candidate -> none { it.id == candidate.id } }
                .forEach { add(it) }
        }
    return HomeData(heroes = heroes, rails = railList)
}

fun runtimeText(minutes: Int?): String? {
    if (minutes == null || minutes <= 0) return null
    val h = minutes / 60
    val m = minutes % 60
    return if (h == 0) {
        "${m}m"
    } else if (m == 0) {
        "${h}h"
    } else {
        "${h}h ${m}m"
    }
}

private fun DetailsDto.toDetailUi(item: MediaUi): DetailUi {
    val mappedSeasons =
        seasons
            .orEmpty()
            .mapNotNull { s ->
                val number = s.season_number ?: s.number ?: return@mapNotNull null
                val count = s.episode_count ?: s.episodeCount ?: 0
                if (count <= 0) null else SeasonUi(number, s.name ?: "Season $number", count)
            }.filter { it.number > 0 }
    val finalSeasons =
        if (mappedSeasons.isEmpty()) {
            seasons.orEmpty().mapNotNull { s ->
                val number = s.season_number ?: s.number ?: return@mapNotNull null
                val count = s.episode_count ?: s.episodeCount ?: 0
                if (count <= 0) null else SeasonUi(number, s.name ?: "Season $number", count)
            }
            mappedSeasons.ifEmpty {
                seasons.orEmpty().mapNotNull { s ->
                    val number = s.season_number ?: s.number ?: return@mapNotNull null
                    val count = s.episode_count ?: s.episodeCount ?: 0
                    if (count <= 0) null else SeasonUi(number, s.name ?: "Season $number", count)
                }
            }
        } else {
            mappedSeasons
        }
    val seasonsFinal = if (finalSeasons.isEmpty()) mappedSeasons else finalSeasons
    val similar = (similar ?: recommendations).orEmpty().mapNotNull { it.toUi(item.type) }
    return DetailUi(
        title = title ?: item.title,
        type = item.type,
        overview = overview ?: item.overview,
        poster = poster ?: item.poster,
        backdrop = backdrop ?: item.backdrop,
        rating = rating ?: item.rating,
        year = year ?: item.year,
        releaseDate = release_date,
        runtimeText = runtimeText(runtime),
        genres = genres.orEmpty(),
        cast =
            cast.orEmpty().mapNotNull { c ->
                val name = c.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                CastUi(name, c.character, c.profile ?: c.profile_path)
            },
        seasons = seasonsFinal,
        similar = similar,
    )
}

private fun AnimeDetailsDto.toDetailUi(item: MediaUi): DetailUi {
    val mappedSeasons =
        seasons.orEmpty().mapNotNull { s ->
            val number = s.number ?: return@mapNotNull null
            val count = s.episodeCount ?: 0
            if (count <= 0) null else SeasonUi(number, s.name ?: "Season $number", count)
        }
    val flatSeasons =
        if (mappedSeasons.isEmpty()) {
            val total = numberOfEpisodes ?: episodes
            if (total != null && total > 0) listOf(SeasonUi(1, "Season 1", total)) else emptyList()
        } else {
            mappedSeasons
        }
    return DetailUi(
        title = title ?: item.title,
        type = "anime",
        overview = overview ?: item.overview,
        poster = poster ?: item.poster,
        backdrop = backdrop ?: item.backdrop,
        rating = rating ?: item.rating,
        year = year ?: releaseDate?.take(4) ?: item.year,
        releaseDate = releaseDate,
        runtimeText = runtimeText(runtime),
        genres = genres.orEmpty(),
        cast = emptyList(),
        seasons = flatSeasons,
        similar = emptyList(),
    )
}

/** Normalize the many language spellings the API returns ("in", "Indonesian", ...) to ISO codes. */
fun normalizeLangCode(raw: String?): String =
    when (raw?.trim()?.lowercase()) {
        null, "", "und" -> "und"
        "in", "ind", "indonesian", "bahasa indonesia" -> "id"
        "en", "eng", "english" -> "en"
        else -> raw.trim().lowercase()
    }

fun StreamData.hasSubtitleLanguage(lang: String): Boolean {
    val wanted = normalizeLangCode(lang)
    return subtitles.any { normalizeLangCode(it.code) == wanted }
}

private fun StreamDto.toStreamData(): StreamData {
    val topHeaders = headers.orEmpty()
    val mappedSources =
        sources.orEmpty().mapNotNull { s ->
            val url = s.url?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SourceUi(
                url = url,
                label = s.server ?: provider ?: "Server",
                quality = s.quality,
                headers = s.headers?.takeIf { it.isNotEmpty() } ?: topHeaders,
            )
        }
    val mappedSubs =
        subtitles.orEmpty().mapNotNull { sub ->
            val url = sub.url?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val code = normalizeLangCode(sub.code)
            SubtitleUi(code = code, label = code.uppercase(), url = url)
        }
    return StreamData(
        provider = provider ?: server ?: "server",
        sources = mappedSources,
        subtitles = mappedSubs,
        alternates = alternates.orEmpty(),
    )
}
