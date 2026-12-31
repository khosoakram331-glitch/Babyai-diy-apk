package com.example.data.local

import kotlinx.coroutines.flow.Flow

class BabyAiRepository(
    private val dao: BabyAiDao,
    val settingsStore: SettingsStore
) {
    val messages: Flow<List<ChatMessageEntity>> = dao.observeMessages()
    val notes: Flow<List<NoteEntity>> = dao.observeNotes()
    val tasks: Flow<List<TaskReminderEntity>> = dao.observeTasks()
    val memories: Flow<List<MemoryFactEntity>> = dao.observeMemories()
    val settings: Flow<BabyAiSettings> = settingsStore.settingsFlow

    suspend fun addMessage(
        role: String,
        text: String,
        source: String = "offline_cmd",
        languageTag: String = "en"
    ): Long = dao.insertMessage(
        ChatMessageEntity(
            role = role,
            text = text,
            source = source,
            languageTag = languageTag
        )
    )

    suspend fun countMessages(): Int = dao.countMessages()

    suspend fun getRecentMessagesOnce(limit: Int = 20): List<ChatMessageEntity> =
        dao.getRecentMessagesOnce(limit)

    suspend fun clearMessages() = dao.clearMessages()

    suspend fun addNote(title: String, content: String, category: String = "General"): Long =
        dao.insertNote(NoteEntity(title = title.trim(), content = content.trim(), category = category))

    suspend fun toggleNotePin(note: NoteEntity) = dao.updateNote(note.copy(isPinned = !note.isPinned))

    suspend fun updateNote(note: NoteEntity) = dao.updateNote(note)

    suspend fun deleteNote(id: Long) = dao.deleteNoteById(id)

    suspend fun addTask(title: String, dueLabel: String = "", isReminder: Boolean = false): Long =
        dao.insertTask(TaskReminderEntity(title = title.trim(), dueLabel = dueLabel.trim(), isReminder = isReminder))

    suspend fun toggleTaskComplete(task: TaskReminderEntity) =
        dao.updateTask(task.copy(isCompleted = !task.isCompleted))

    suspend fun deleteTask(id: Long) = dao.deleteTaskById(id)

    suspend fun rememberFact(key: String, value: String): Long =
        dao.insertMemory(MemoryFactEntity(key = key.trim(), value = value.trim()))

    suspend fun getAllMemoriesOnce(): List<MemoryFactEntity> = dao.getAllMemoriesOnce()

    suspend fun deleteMemory(id: Long) = dao.deleteMemoryById(id)

    suspend fun clearMemories() = dao.clearMemories()
}
