package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.*

internal class GameNativeMenus(private val session: Session) {
    private val menus get() = session.menus
    private val library get() = session.library
    private val client get() = library.gameNativeApp?.gameNative
    private val links get() = library.shelves.steamLinks
    private var watched: Menu? = null
    private var redraw: () -> Unit = {}

    private fun watchClient(update: () -> Unit) {
        watched = menus.page
        redraw = update
    }

    fun refresh() {
        val page = watched ?: return
        if (session.nav.sheet != Sheet.Menu || page !== menus.page) return
        val selected = page.options.getOrNull(session.nav.row)
        redraw()
        // A newly available Play action must not inherit focus from Rename or Remove.
        val options = session.options()
        val row = options.indexOfFirst { it.label == selected?.label && it.value == selected.value }
        session.show(Sheet.Menu, if (row >= 0) row else options.indexOfFirst {
            it.label == "Back to library"
        }.coerceAtLeast(0))
    }

    fun show() {
        val installed = client
        val status = when {
            !library.loaded -> "Checking GameNative…"
            installed == null -> "Install or enable GameNative to link a game."
            !installed.supportsLaunch -> "Version ${installed.version} · Open app only. Update GameNative for title links."
            else -> "Version ${installed.version} · Steam launch supported. Link games you have set up in GameNative."
        }
        menus.menu(GAME_NATIVE, "$status\nManual links · Installation and play status are unverified.", buildList {
            if (installed?.supportsLaunch == true) add(Option("Link Steam game") { add() })
            library.gameNativeApp?.let { app ->
                add(Option("Open GameNative", "Client only") { session.playCopy(app) })
            }
            if (links.isNotEmpty()) add(Option("Browse linked games", links.size.toString()) {
                session.browse(ViewSpec(system = GAME_NATIVE, role = Role.Game), GAME_NATIVE, Section.Systems)
            })
            add(Option("Back to library") { session.show(null) })
            links.sortedBy { it.title.lowercase() }.forEach { link ->
                add(Option(link.title, "Steam ${link.appId}") { manage(link) })
            }
        })
        watchClient(::show)
    }

    fun add() {
        val installed = client?.takeIf { it.supportsLaunch } ?: return show()
        askTitle(installed.publisher)
    }

    private fun askTitle(publisher: String) {
        menus.prompt("Game title", "") { input ->
            val title = input.trim()
            if (title.length !in 1..100 || title.any { it.isISOControl() }) {
                message("Enter a title of 1–100 characters.") { askTitle(publisher) }
            } else askId(title, publisher)
        }
    }

    private fun askId(title: String, publisher: String) {
        menus.prompt("Steam app ID or store URL", "") { input ->
            val id = steamAppId(input)
            val installed = client
            val previous = links.find { it.appId == id }
            when {
                installed?.supportsLaunch != true -> show()
                id == null -> message("Use the number after /app/ in a Steam store URL, or paste the full store URL.") { askId(title, publisher) }
                previous != null -> menus.menu("Already linked", "${previous.title} · Steam $id",
                    listOf(Option("Manage existing link") { manage(previous) },
                        Option("Enter a different ID") { askId(title, publisher) }), ::show)
                else -> review(SteamLink(id, title, installed.publisher),
                    changedPublisher = installed.publisher != publisher ||
                        (links.isNotEmpty() && links.none { it.publisher == installed.publisher }))
            }
        }
    }

    private fun message(text: String, retry: () -> Unit) {
        menus.menu("Check Steam link", text, listOf(Option("Try again", run = retry), Option("Cancel", run = ::show)), ::show)
    }

    private fun review(link: SteamLink, previous: SteamLink? = null, changedPublisher: Boolean = previous != null) {
        fun save(test: Boolean) {
            if (link.problem(client) != null || links.find { it.id == link.id } != previous) return show()
            library.saveLink(link)
            session.browse(ViewSpec(system = GAME_NATIVE, role = Role.Game), GAME_NATIVE, Section.Systems)
            val pane = session.nav.owner
            session.items(pane).find { it.id == library.shelves.rootId(link.id) }?.let {
                session.select(pane, it)
                session.save()
            }
            if (test) session.playCopy(link.entry(client))
        }
        val warning = if (changedPublisher)
            "Publisher changed. Confirm only if you trust this installation." else
            "Check the ID. GameNative handles sign-in, installation and save sync."
        val cancel = Option("Cancel", run = ::show)
        val actions = listOf(Option("Save link") { save(false) }, Option("Save and test launch") { save(true) })
        menus.menu("Review Steam link", "${link.title} · Steam ${link.appId}\nGameNative ${client?.version} · $warning",
            if (changedPublisher) listOf(cancel) + actions else actions + cancel, ::show)
        watchClient {
            if (link.problem(client) == null) review(link, previous, changedPublisher) else show()
        }
    }

    fun manage(link: SteamLink) {
        val installed = client
        val status = link.problem(installed) ?: "Linked · game installation unverified"
        menus.menu(link.title, "Steam ${link.appId} · $status", buildList {
            if (link.problem(installed) == null) add(Option("Test launch", GAME_NATIVE) {
                session.playCopy(link.entry(client))
            })
            if (installed?.supportsLaunch == true && installed.publisher != link.publisher) {
                add(Option("Review changed publisher") { review(link.copy(publisher = installed.publisher), link) })
            }
            if (library.gameNativeApp != null) add(Option("Open GameNative", "Client only") {
                library.gameNativeApp?.let(session::playCopy)
            })
            add(Option("Rename link") {
                menus.prompt("Game title", link.title) { input ->
                    val title = input.trim()
                    if (title.length !in 1..100 || title.any { it.isISOControl() }) {
                        message("Use a title of 1–100 characters.") { manage(link) }
                    } else if (link in links) {
                        val renamed = link.copy(title = title)
                        library.saveLink(renamed)
                        session.refresh()
                        manage(renamed)
                    }
                }
            })
            add(Option("Remove link") {
                menus.menu("Remove Steam link?", "Remove ${link.title} from Pixeldust, including Favorites, collections and recent items. Game files and saves stay in GameNative.",
                    listOf(Option("Cancel") { manage(link) }, Option("Remove link") {
                        library.unlink(link)
                        session.refresh()
                    })) { manage(link) }
            })
            add(Option("Back to library") { session.show(null) })
        }) { session.show(null) }
        watchClient { manage(link) }
    }
}
