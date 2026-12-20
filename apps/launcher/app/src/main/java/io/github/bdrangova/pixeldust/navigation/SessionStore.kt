package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.LibraryStore

interface SessionStore : LibraryStore {
    fun navigation(): Navigation
    fun save(nav: Navigation)
    fun mapping(): Mapping
    fun save(mapping: Mapping)
    var hasReturned: Boolean
    fun appearance(): Appearance
    fun save(appearance: Appearance)
}
