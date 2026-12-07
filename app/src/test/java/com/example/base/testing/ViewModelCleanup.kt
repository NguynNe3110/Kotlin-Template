package com.example.base.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore

/** Own each test instance through the public provider API so store.clear() cancels its scope. */
fun <T : ViewModel> ViewModelStore.retainForCleanup(key: String, instance: T) {
    val factory = object : ViewModelProvider.Factory {
        override fun <R : ViewModel> create(modelClass: Class<R>): R = requireNotNull(modelClass.cast(instance))
    }
    ViewModelProvider(this, factory)["$key-${System.identityHashCode(instance)}", instance.javaClass]
}
