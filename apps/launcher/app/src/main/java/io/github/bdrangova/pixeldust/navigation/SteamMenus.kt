package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.*

internal class SteamMenus(private val session: Session, private val hub: Boolean) {
    private val menus get() = session.menus
    private val library get() = session.library
    private val system get() = if (hub) GAME_HUB else GAME_NATIVE
    private val app get() = if (hub) library.gameHubApp else library.gameNativeApp
    private val client get() = if (hub) app?.gameHub else app?.gameNative
    private val canLink get() = client != null && (hub || client?.supportsLaunch == true)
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
        val assigned = links.filter { it.viaHub == hub }
        val status = when {
            !library.loaded -> "Checking $system…"
            installed == null -> "Install or enable $system to link a game."
            hub -> "Stock ${installed.version} · Client only. Choose the game inside GameHub. No import, details or direct launch."
            !installed.supportsLaunch -> "Version ${installed.version} · Open app only. Update GameNative for title links."
            else -> "Version ${installed.version} · Steam launch supported. Link games you have set up in GameNative."
        }
        menus.menu(system, "$status\nManual links · Installation and play status are unverified.", buildList {
            if (canLink) add(Option("Link Steam game") { add() })
            app?.let { app ->
                add(Option("Open $system", "Client only") { session.playCopy(app) })
            }
            if (assigned.isNotEmpty()) add(Option("Browse linked games", assigned.size.toString()) {
                session.browse(ViewSpec(system = system, role = Role.Game), system, Section.Systems)
            })
            add(Option("Back to library") { session.show(null) })
            assigned.sortedBy { it.title.lowercase() }.forEach { link ->
                add(Option(link.title, "Steam ${link.appId}") { manage(link) })
            }
        })
        watchClient(::show)
    }

    fun add() {
        val installed = client?.takeIf { canLink } ?: return show()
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
                installed == null || !canLink -> show()
                id == null -> message("Use the number after /app/ in a Steam store URL, or paste the full store URL.") { askId(title, publisher) }
                previous != null -> menus.menu("Already linked", "${previous.title} · Steam $id",
                    listOf(Option("Manage existing link") { session.steamMenus(previous.viaHub).manage(previous) },
                        Option("Enter a different ID") { askId(title, publisher) }), ::show)
                else -> review(SteamLink(id, title, installed.publisher, hub),
                    changedPublisher = installed.publisher != publisher ||
                        publisherChanged(installed.publisher))
            }
        }
    }

    private fun publisherChanged(publisher: String): Boolean {
        val known = links.mapNotNull { if (it.viaHub == hub) it.publisher else it.otherPublisher }
        return known.isNotEmpty() && publisher !in known
    }

    private fun message(text: String, retry: () -> Unit) {
        menus.menu("Check Steam link", text, listOf(Option("Try again", run = retry), Option("Cancel", run = ::show)), ::show)
    }

    private fun review(link: SteamLink, previous: SteamLink? = null, changedPublisher: Boolean = previous != null) {
        fun save(test: Boolean) {
            if (link.problem(client) != null || links.find { it.id == link.id } != previous) return show()
            library.saveLink(link)
            session.browse(ViewSpec(system = system, role = Role.Game), system, Section.Systems)
            val pane = session.nav.owner
            session.items(pane).find { it.id == library.shelves.rootId(link.id) }?.let {
                session.select(pane, it)
                session.save()
            }
            if (test) session.playCopy(link.entry(client))
        }
        val warning = if (changedPublisher)
            "Publisher changed. Confirm only if you trust this installation." else
            if (hub) "Open GameHub only. Choose the game in the client." else
            "Check the ID. GameNative handles sign-in, installation and save sync."
        val cancel = Option("Cancel", run = ::show)
        val actions = listOf(Option("Save link") { save(false) }, Option(if (hub) "Save and open GameHub" else "Save and test launch") { save(true) })
        menus.menu("Review Steam link", "${link.title} · Steam ${link.appId}\n$system ${client?.version} · $warning",
            if (changedPublisher) listOf(cancel) + actions else actions + cancel, ::show)
        watchClient {
            if (link.problem(client) == null) review(link, previous, changedPublisher) else show()
        }
    }

    private fun changeClient(previous: SteamLink) {
        val publisher = client?.publisher ?: return show()
        val updated = previous.copy(viaHub = hub, publisher = publisher, otherPublisher = previous.publisher)
        val changed = previous.otherPublisher?.let { it != publisher } ?: publisherChanged(publisher)
        review(updated, previous, changed)
    }

    fun manage(link: SteamLink) {
        val installed = client
        val status = link.problem(installed) ?: if (hub) "Client only · Select the game in GameHub" else "Linked · game installation unverified"
        menus.menu(link.title, "Steam ${link.appId} · $status", buildList {
            if (!hub && link.problem(installed) == null) add(Option("Test launch", GAME_NATIVE) {
                session.playCopy(link.entry(client))
            })
            if (installed != null && canLink && installed.publisher != link.publisher) {
                add(Option("Review changed publisher") { review(link.copy(publisher = installed.publisher), link) })
            }
            if (app != null && (!hub || link.problem(installed) == null)) add(Option("Open $system", "Client only") {
                if (hub) session.playCopy(link.entry(client)) else app?.let(session::playCopy)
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
            val other = session.steamMenus(!hub)
            if (other.canLink) add(Option("Use ${other.system}", if (hub) "Launch game" else "Client only") {
                other.changeClient(link)
            })
            add(Option("Remove link") {
                menus.menu("Remove Steam link?", "Remove ${link.title} from Pixeldust, including Favorites, collections and recent items. Game files and saves stay in the client.",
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
