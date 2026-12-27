package com.github.mikan.workout.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/**
 * テストの Recomposer は main 以外のスレッドで止まり、main で動く molecule とロックを取り合って固まることがある。
 * テストの @After でこのストアを clear し、先に molecule を止める
 */
internal inline fun <reified T : ViewModel> ViewModelStore.create(crossinline make: () -> T): T =
  ViewModelProvider.create(this, viewModelFactory { initializer { make() } })[T::class]
