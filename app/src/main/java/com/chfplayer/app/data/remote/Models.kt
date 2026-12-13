package com.chfplayer.app.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * DTOs for the frameXTV API. Every field is nullable with a default and the
 * Json instance ignores unknown keys, so small upstream schema changes do
 * not crash the app.
 */
@Serializable
data class MediaDto(
    val id: String? = null,
    val title: String? = null,
    val type: String? = null,
    val rating: String? = null,
    val image: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val year: String? = null,
    val overview: String? = null,
    val synopsis: String? = null,
    val genres: List<String>? = null,
) {
    val posterUrl: String? get() = poster ?: image
    val description: String? get() = overview ?: synopsis
}

@Serializable
data class RailDto(
    val success: Boolean? = null,
    val page: Int? = null,
    val totalPages: Int? = null,
    val totalResults: Int? = null,
    val results: List<MediaDto> = emptyList(),
)

@Serializable
data class RailsDto(
    val trending_movies: RailDto? = null,
    val popular_movies: RailDto? = null,
    val popular_tv: RailDto? = null,
    val popular_anime: RailDto? = null,
    val new_releases: RailDto? = null,
    val action_movies: RailDto? = null,
    val scifi_movies: RailDto? = null,
    val thriller_movies: RailDto? = null,
    val comedy_movies: RailDto? = null,
    val airing_anime: RailDto? = null,
)

@Serializable
data class HomeDto(
    val success: Boolean? = null,
    val timestamp: Long? = null,
    val generation_time_ms: Int? = null,
    val hero: MediaDto? = null,
    val rails: RailsDto? = null,
)

@Serializable
data class SeasonDto(
    val season_number: Int? = null,
    val number: Int? = null,
    val name: String? = null,
    val episode_count: Int? = null,
    val episodeCount: Int? = null,
)

@Serializable
data class CastDto(
    val id: Int? = null,
    val name: String? = null,
    val character: String? = null,
    val profile: String? = null,
    val profile_path: String? = null,
)

@Serializable
data class DetailsDto(
    val success: Boolean? = null,
    val id: String? = null,
    val title: String? = null,
    val type: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val genres: List<String>? = null,
    val rating: String? = null,
    val release_date: String? = null,
    val year: String? = null,
    val runtime: Int? = null,
    val original_language: String? = null,
    val number_of_seasons: Int? = null,
    val seasons: List<SeasonDto>? = null,
    val cast: List<CastDto>? = null,
    val similar: List<MediaDto>? = null,
    val recommendations: List<MediaDto>? = null,
)

@Serializable
data class AnimeSeasonDto(
    val id: String? = null,
    val number: Int? = null,
    val name: String? = null,
    val episodeCount: Int? = null,
    val poster: String? = null,
)

@Serializable
data class AnimeDetailsDto(
    val success: Boolean? = null,
    val id: String? = null,
    val anilistId: String? = null,
    val type: String? = null,
    val title: String? = null,
    val originalTitle: String? = null,
    val overview: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val releaseDate: String? = null,
    val year: String? = null,
    val rating: String? = null,
    val genres: List<String>? = null,
    val runtime: Int? = null,
    val status: String? = null,
    val format: String? = null,
    val episodes: Int? = null,
    val numberOfEpisodes: Int? = null,
    val seasons: List<AnimeSeasonDto>? = null,
    val numberOfSeasons: Int? = null,
)

@Serializable
data class SourceDto(
    val url: String? = null,
    val quality: String? = null,
    val type: String? = null,
    val server: String? = null,
    val skipProxy: Boolean? = null,
    val headers: Map<String, String>? = null,
)

@Serializable
data class SubtitleDto(
    val lang: String? = null,
    val label: String? = null,
    val language: String? = null,
    val url: String? = null,
) {
    val code: String? get() = lang ?: language ?: label
}

@Serializable
data class StreamDto(
    val success: Boolean? = null,
    val provider: String? = null,
    val server: String? = null,
    val sources: List<SourceDto>? = null,
    val subtitles: List<SubtitleDto>? = null,
    val imdbId: String? = null,
    val alternates: List<String>? = null,
    val headers: Map<String, String>? = null,
    val errors: JsonElement? = null,
)
