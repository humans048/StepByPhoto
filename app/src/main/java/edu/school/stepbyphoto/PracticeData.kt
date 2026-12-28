package edu.school.stepbyphoto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class Step(val text: String, val photo: String = "", val audio: String = "", val demo: String = "")
data class Task(val id: String, val title: String, val steps: List<Step>)

private fun demoTask(id: String, title: String, vararg prompts: String) =
    Task(id, title, prompts.mapIndexed { index, prompt -> Step(prompt, demo = "${id}_${index + 1}") })

val starterTasks = listOf(
    demoTask("wash", "洗手", "用水打濕雙手", "按一下洗手乳", "搓洗手心、手背和指縫", "沖乾淨，再把手擦乾"),
    demoTask("cookie", "餅乾包裝", "把空袋打開", "把餅乾放進袋裡", "把袋口封好", "將包好的餅乾放進托盤"),
)

@Entity(tableName = "tasks")
data class TaskRow(@PrimaryKey val id: String, val title: String, val stepsJson: String)

@Entity(tableName = "practice")
data class PracticeRow(
    @PrimaryKey val id: String, val task: String, val total: Int, val completed: Int,
    val help: Int, val helpSteps: String, val finished: Boolean, val time: Long,
)

@Dao
interface PracticeDao {
    @Query("SELECT * FROM tasks ORDER BY rowid") fun tasks(): List<TaskRow>
    @Query("SELECT * FROM practice ORDER BY time DESC LIMIT 100") fun history(): List<PracticeRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun saveTask(task: TaskRow)
    @Insert(onConflict = OnConflictStrategy.IGNORE) fun finish(record: PracticeRow)
}

@Database(entities = [TaskRow::class, PracticeRow::class], version = 1, exportSchema = false)
abstract class PracticeDatabase : RoomDatabase() {
    abstract fun dao(): PracticeDao
}

class PracticeRepository(private val context: Context) {
    private val database = Room.databaseBuilder(context, PracticeDatabase::class.java, "practice.db").build()
    private val dao = database.dao()
    fun close() = database.close()

    fun tasks(): List<Task> {
        val overrides = dao.tasks().associate { row ->
            val values = JSONArray(row.stepsJson)
            row.id to Task(row.id, row.title, List(values.length()) { index ->
                val s = values.getJSONObject(index)
                Step(s.getString("text"), s.optString("photo"), s.optString("audio"), s.optString("demo"))
            })
        }
        return starterTasks.map { overrides[it.id] ?: it } + overrides.values.filter { saved ->
            starterTasks.none { it.id == saved.id }
        }
    }

    fun save(task: Task) {
        val values = JSONArray()
        task.steps.forEach { step ->
            values.put(JSONObject().put("text", step.text.trim()).put("photo", step.photo)
                .put("audio", step.audio).put("demo", step.demo))
        }
        dao.saveTask(TaskRow(task.id, task.title.trim(), values.toString()))
    }

    fun history() = dao.history()
    fun finish(record: PracticeRow) = dao.finish(record)

    fun importMedia(uri: Uri, photo: Boolean): String {
        val folder = File(context.filesDir, "media").apply { mkdirs() }
        val target = File(folder, UUID.randomUUID().toString() + if (photo) ".jpg" else ".audio")
        val resolver = context.contentResolver
        try {
            if (photo) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                require(bounds.outWidth > 0 && bounds.outHeight > 0)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                val image = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: error("無法讀取照片")
                image.useBitmap { target.outputStream().use { out -> check(image.compress(Bitmap.CompressFormat.JPEG, 88, out)) } }
            } else {
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var size = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            require(size <= 15 * 1024 * 1024) { "音檔大小超過 15 MB" }
                            output.write(buffer, 0, count)
                        }
                        require(size > 0)
                    }
                } ?: error("無法讀取音檔")
            }
            return target.absolutePath
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }
}

private inline fun Bitmap.useBitmap(action: () -> Unit) {
    try { action() } finally { recycle() }
}
