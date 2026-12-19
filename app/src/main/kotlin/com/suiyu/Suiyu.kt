package com.suiyu

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.suiyu.domain.*
import com.suiyu.storage.SuiyuStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class Suiyu : Application() {
  val store by lazy { SuiyuStore(this) }
}

val Context.store
  get() = (applicationContext as Suiyu).store

class Journal(private val app: Application) : AndroidViewModel(app) {
  val data =
      app.store.changes
          .flowOn(Dispatchers.Default)
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
  val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val saving = MutableStateFlow(false)

  init {
    viewModelScope.launch(Dispatchers.IO) {
      app.store.purge()
      refreshSideEffects()
    }
  }

  private suspend fun refreshSideEffects() {
    try {
      synchronize(app)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      messages.emit("数据已保存，提醒或桌面更新失败，请重新打开应用")
    }
  }

  fun change(done: () -> Unit = {}, block: suspend SuiyuStore.() -> Unit) {
    if (!saving.compareAndSet(false, true)) {
      messages.tryEmit("上一项操作尚未完成，请稍后再试")
      return
    }
    viewModelScope.launch {
      try {
        withContext(Dispatchers.IO) { block(app.store) }
        done()
        // 数据已提交。提醒和组件由 syncLock 串行刷新，不阻塞下一次保存。
        viewModelScope.launch(Dispatchers.IO) { refreshSideEffects() }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        messages.emit(e.message ?: "操作未完成，请重试")
      } finally {
        saving.value = false
      }
    }
  }
}
