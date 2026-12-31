package com.linn.linnclip.data.local

import com.linn.linnclip.domain.model.SavedClip
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Keeps saved clips in a JSON file in app-private storage. */
class LinnClipLibraryStore(private val file: File) {

    private val mutex = Mutex()
    private val items = MutableStateFlow(readAll())

    fun observe(): Flow<List<SavedClip>> = items.asStateFlow()

    suspend fun add(clip: SavedClip) = mutex.withLock {
        // Saving the same job twice replaces the old entry instead of duplicating it.
        update(listOf(clip) + items.value.filterNot { it.id == clip.id })
    }

    suspend fun delete(id: String) = mutex.withLock {
        update(items.value.filterNot { it.id == id })
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = mutex.withLock {
        update(items.value.map { if (it.id == id) it.copy(isFavorite = favorite) else it })
    }

    private suspend fun update(next: List<SavedClip>) {
        withContext(Dispatchers.IO) { file.writeText(toJson(next).toString()) }
        items.value = next
    }

    private fun readAll(): List<SavedClip> {
        if (!file.exists()) return emptyList()
        return runCatching { fromJson(JSONArray(file.readText())) }.getOrDefault(emptyList())
    }

    private fun toJson(clips: List<SavedClip>): JSONArray = JSONArray().apply {
        clips.forEach { clip ->
            put(
                JSONObject()
                    .put("id", clip.id)
                    .put("title", clip.title)
                    .put("createdAtMillis", clip.createdAtMillis)
                    .put("videoPath", clip.videoPath)
                    .put("transcriptText", clip.transcriptText)
                    .put("isDemo", clip.isDemo)
                    .put("isFavorite", clip.isFavorite)
                    .put("tool", clip.tool),
            )
        }
    }

    private fun fromJson(array: JSONArray): List<SavedClip> =
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SavedClip(
                id = item.optString("id"),
                title = item.optString("title"),
                createdAtMillis = item.optLong("createdAtMillis"),
                videoPath = item.optString("videoPath"),
                transcriptText = item.optString("transcriptText"),
                isDemo = item.optBoolean("isDemo"),
                isFavorite = item.optBoolean("isFavorite"),
                tool = item.optString("tool").ifBlank { "recap" },
            )
        }
}
