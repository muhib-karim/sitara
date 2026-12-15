package app.sitara.music.source.youtube

import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.MoodSection
import com.grack.nanojson.JsonObject

internal const val MOOD_PAGE_BROWSE_ID = "FEmusic_moods_and_genres_category"

internal fun parseSuggestions(response: JsonObject): List<String> = response.getArray("contents").objects()
    .flatMap { it.getObject("searchSuggestionsSectionRenderer").getArray("contents").objects() }
    .mapNotNull { it.getObject("searchSuggestionRenderer").getObject("navigationEndpoint").getObject("searchEndpoint").getString("query") }

internal fun parseMoods(response: JsonObject): List<MoodSection> =
    response.getObject("contents").getObject("singleColumnBrowseResultsRenderer").getArray("tabs").objects().firstOrNull().orEmpty()
        .getObject("tabRenderer").getObject("content").getObject("sectionListRenderer").getArray("contents").objects()
        .mapNotNull { section ->
            val grid = section.getObject("gridRenderer")
            val title = grid.getObject("header").getObject("gridHeaderRenderer").getObject("title").runsText()
            val moods = grid.getArray("items").objects().mapNotNull { it.getObject("musicNavigationButtonRenderer").toMood() }
            MoodSection(title, moods).takeIf { title.isNotEmpty() && moods.isNotEmpty() }
        }

private fun JsonObject.toMood(): Mood? {
    val endpoint = getObject("clickCommand").getObject("browseEndpoint")
    if (endpoint.getString("browseId") != MOOD_PAGE_BROWSE_ID) return null
    val title = getObject("buttonText").getArray("runs").objects().firstOrNull()?.getString("text") ?: return null
    val color = getObject("solid").getNumber("leftStripeColor")?.toLong()?.toInt() ?: return null
    return Mood(title, color, endpoint.getString("params") ?: return null)
}
