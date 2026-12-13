package com.chfplayer.app

import com.chfplayer.app.data.remote.FramexClient
import com.chfplayer.app.data.remote.HomeDto
import com.chfplayer.app.data.remote.RailDto
import com.chfplayer.app.data.remote.StreamDto
import com.chfplayer.app.data.repository.runtimeText
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    private val json = FramexClient().json

    @Test
    fun parsesHomeResponse() {
        val body =
            """
            {
              "success": true,
              "timestamp": 1797142764,
              "generation_time_ms": 50,
              "hero": {"id":"603","title":"The Matrix","type":"movie","rating":"8.3",
                       "poster":"https://image.tmdb.org/p.jpg","backdrop":"https://image.tmdb.org/b.jpg",
                       "year":"1999","overview":"Neo learns the truth."},
              "rails": {
                "trending_movies": {"success":true,"page":1,"totalPages":500,"totalResults":10000,
                  "results":[{"id":"603","title":"The Matrix","type":"movie","rating":"8.3"}]},
                "airing_anime": {"success":false,"page":0,"totalPages":0,"totalResults":0,"results":[]}
              }
            }
            """.trimIndent()
        val dto = json.decodeFromString<HomeDto>(body)
        assertEquals("603", dto.hero?.id)
        assertEquals("The Matrix", dto.hero?.title)
        assertEquals(
            1,
            dto.rails
                ?.trending_movies
                ?.results
                ?.size,
        )
        assertTrue(
            dto.rails
                ?.airing_anime
                ?.results
                .isNullOrEmpty(),
        )
    }

    @Test
    fun parsesAnimeSearchItemWithSynopsis() {
        val body =
            """
            {"success":true,"page":1,"totalPages":8,"totalResults":38,"results":[
              {"id":"1735","title":"Naruto: Shippuden","type":"anime","year":"2007",
               "poster":"https://media.kitsu.app/p.jpg","backdrop":"https://media.kitsu.app/b.jpg",
               "rating":"8.4","genres":["Action"],"synopsis":"Sequel."}
            ]}
            """.trimIndent()
        val dto = json.decodeFromString<RailDto>(body)
        val item = dto.results.single()
        assertEquals("1735", item.id)
        assertEquals("Sequel.", item.description)
        assertEquals("https://media.kitsu.app/p.jpg", item.posterUrl)
    }

    @Test
    fun parsesStreamResponse() {
        val body =
            """
            {"success":true,"provider":"electro_dragon",
             "sources":[{"url":"https://proxy.example/master.m3u8","quality":"auto","type":"hls",
                          "server":"Electro Dragon I","skipProxy":true}],
             "subtitles":[{"lang":"es","url":"https://subs.example/a.srt"}],
             "alternates":["royal_champion"]}
            """.trimIndent()
        val dto = json.decodeFromString<StreamDto>(body)
        assertEquals("electro_dragon", dto.provider)
        assertEquals(1, dto.sources?.size)
        assertEquals("https://proxy.example/master.m3u8", dto.sources?.first()?.url)
        assertEquals("es", dto.subtitles?.first()?.code)
        assertEquals(listOf("royal_champion"), dto.alternates)
    }

    @Test
    fun runtimeFormatting() {
        assertEquals("2h 16m", runtimeText(136))
        assertEquals("1h", runtimeText(60))
        assertEquals("45m", runtimeText(45))
    }
}
