package br.com.setrem.forum.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.savedPostsDataStore: DataStore<Preferences> by preferencesDataStore(name = "saved_posts")

/** Ids dos posts salvos, guardados só no aparelho e separados por usuário. */
class SavedPostsStore(context: Context) {
    private val store = context.applicationContext.savedPostsDataStore

    private fun key(uid: String) = stringSetPreferencesKey("saved_$uid")

    fun savedIds(uid: String): Flow<Set<String>> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[key(uid)] ?: emptySet() }
        .distinctUntilChanged()

    suspend fun toggle(uid: String, postId: String) {
        store.edit { prefs ->
            val current = prefs[key(uid)] ?: emptySet()
            prefs[key(uid)] = if (postId in current) current - postId else current + postId
        }
    }

    suspend fun remove(uid: String, postId: String) {
        store.edit { prefs ->
            val current = prefs[key(uid)] ?: return@edit
            if (postId in current) prefs[key(uid)] = current - postId
        }
    }
}
