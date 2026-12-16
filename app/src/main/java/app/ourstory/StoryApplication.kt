package app.ourstory

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import app.ourstory.data.StoryRepository

private val Context.storyDataStore by preferencesDataStore("our_story")

class StoryApplication : Application() {
    internal val repository: StoryRepository by lazy { StoryRepository(storyDataStore) }
}

val Context.storyApp: StoryApplication
    get() = applicationContext as StoryApplication
