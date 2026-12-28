package edu.school.stepbyphoto

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Practice, Help, Summary, Staff, Edit, History }

class PracticeViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = PracticeRepository(app)
    var screen by mutableStateOf(Screen.Home)
        private set
    var tasks by mutableStateOf(starterTasks)
        private set
    var history by mutableStateOf(emptyList<PracticeRow>())
        private set
    var active by mutableStateOf<Task?>(null)
        private set
    var position by mutableStateOf(0)
        private set
    var progress by mutableStateOf(0)
        private set
    var helpSteps by mutableStateOf(emptyList<Int>())
        private set
    var result by mutableStateOf<PracticeRow?>(null)
        private set
    var draft by mutableStateOf<Task?>(null)
        private set
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf("")
        private set
    private var sessionId = ""
    val step get() = active?.steps?.getOrNull(position)

    init {
        busy = false
        work { tasks = withContext(Dispatchers.IO) { repository.tasks() } }
    }

    fun navigate(destination: Screen) {
        if (busy) return
        error = ""
        if (destination == Screen.History) {
            work {
                history = withContext(Dispatchers.IO) { repository.history() }
                screen = destination
            }
        } else screen = destination
    }

    fun start(task: Task) {
        if (busy) return
        error = ""
        active = task
        position = 0
        progress = 0
        helpSteps = emptyList()
        result = null
        sessionId = UUID.randomUUID().toString()
        screen = Screen.Practice
    }

    fun previous() {
        if (!busy && position > 0) position -= 1
    }

    fun requestHelp() {
        if (busy || screen != Screen.Practice) return
        helpSteps = helpSteps + (position + 1)
        screen = Screen.Help
    }

    fun next() {
        val task = active ?: return
        if (busy || screen != Screen.Practice) return
        progress = maxOf(progress, position + 1)
        if (position == task.steps.lastIndex) finish(true) else position += 1
    }

    fun finish(finished: Boolean) {
        val task = active ?: return
        if (busy || screen != Screen.Practice) return
        val row = PracticeRow(sessionId, task.title, task.steps.size, progress, helpSteps.size,
            helpSteps.distinct().sorted().joinToString("、"), finished, System.currentTimeMillis())
        work {
            withContext(Dispatchers.IO) { repository.finish(row) }
            result = row
            screen = Screen.Summary
        }
    }

    fun edit(task: Task? = null) {
        if (busy) return
        draft = task ?: Task(UUID.randomUUID().toString(), "", List(3) { Step("") })
        navigate(Screen.Edit)
    }

    fun title(value: String) {
        error = ""
        draft = draft?.copy(title = value.take(30))
    }

    fun updateStep(index: Int, action: (Step) -> Step) {
        val task = draft ?: return
        error = ""
        draft = task.copy(steps = task.steps.mapIndexed { i, s -> if (i == index) action(s) else s })
    }

    fun move(index: Int, direction: Int) {
        val task = draft ?: return
        val steps = task.steps.toMutableList()
        if (index + direction !in steps.indices) return
        steps.add(index + direction, steps.removeAt(index))
        draft = task.copy(steps = steps)
    }

    fun resize(index: Int? = null) {
        val task = draft ?: return
        val steps = task.steps
        draft = when {
            index == null && steps.size < 6 -> task.copy(steps = steps + Step(""))
            index != null && steps.size > 3 -> task.copy(steps = steps.filterIndexed { i, _ -> i != index })
            else -> task
        }
    }

    fun importMedia(index: Int, uri: Uri, photo: Boolean) = work {
        val path = withContext(Dispatchers.IO) { repository.importMedia(uri, photo) }
        updateStep(index) { if (photo) it.copy(photo = path) else it.copy(audio = path) }
    }

    fun save() {
        val task = draft ?: return
        if (task.title.isBlank()) {
            error = "請填任務名稱。"
            return
        }
        val missing = task.steps.indexOfFirst { it.text.isBlank() }
        if (missing >= 0) {
            error = "請填第 ${missing + 1} 步的說明。"
            return
        }
        work {
            tasks = withContext(Dispatchers.IO) { repository.save(task); repository.tasks() }
            draft = null
            screen = Screen.Staff
        }
    }

    private fun work(action: suspend () -> Unit) {
        if (busy) return
        error = ""
        busy = true
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (exception: Exception) {
                android.util.Log.e("StepByPhoto", "Local operation failed", exception)
                error = "無法完成操作，請確認檔案或稍後重試。"
            } finally {
                busy = false
            }
        }
    }

    override fun onCleared() {
        repository.close()
        super.onCleared()
    }
}
