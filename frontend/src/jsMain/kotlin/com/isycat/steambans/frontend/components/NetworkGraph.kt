package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.data.D3Loader
import com.isycat.steambans.frontend.state.M3ResponsiveState
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import kotlinx.browser.window
import org.jetbrains.compose.web.ExperimentalComposeWebSvgApi
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Article
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.svg.Svg
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.svg.SVGElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private data class TooltipState(
    val visible: Boolean = false,
    val x: Int = 0,
    val y: Int = 0,
    val content: String = "",
)

private class GraphRuntimeState {
    var simulation: dynamic = null
    var rootGroup: dynamic = null
    var tooltipElement: HTMLElement? = null
    val nodesById: MutableMap<String, dynamic> = mutableMapOf()
}

/**
 * Friends Network Graph powered by runtime D3 v7 loaded via `<script src="/d3.min.js">`
 * (zero Node/npm build dependencies, exact 1:1 original D3 force-directed physics).
 */
@OptIn(ExperimentalComposeWebSvgApi::class)
@Composable
fun NetworkGraph(
    mainProfile: ProfileSummary,
    friends: List<FriendData>,
    friendsOfFriends: Map<String, List<FriendData>>,
    friendCounts: Map<String, Int>,
    responsive: M3ResponsiveState,
    onClose: () -> Unit,
) {
    var svgElement by remember { mutableStateOf<SVGElement?>(null) }
    var d3Ready by remember { mutableStateOf(D3Loader.isLoaded()) }
    var width by remember { mutableStateOf(window.innerWidth) }
    var height by remember { mutableStateOf(window.innerHeight) }
    var tooltip by remember { mutableStateOf(TooltipState()) }
    val runtime = remember { GraphRuntimeState() }

    LaunchedEffect(Unit) {
        if (!d3Ready) {
            try {
                D3Loader.ensureLoaded()
                d3Ready = true
            } catch (_: Throwable) {
                // Handled by caller
            }
        }
    }

    DisposableEffect(Unit) {
        var resizeTimerId: Int? = null
        val resizeListener: (Event) -> Unit = {
            resizeTimerId?.let { window.clearTimeout(it) }
            resizeTimerId = window.setTimeout({
                width = window.innerWidth
                height = window.innerHeight
            }, 120)
        }
        window.addEventListener("resize", resizeListener)
        onDispose {
            resizeTimerId?.let { window.clearTimeout(it) }
            window.removeEventListener("resize", resizeListener)
            if (runtime.simulation != null) {
                runtime.simulation.stop()
            }
        }
    }

    LaunchedEffect(svgElement, d3Ready, mainProfile, friends, friendsOfFriends, friendCounts, width, height) {
        val svgEl = svgElement ?: return@LaunchedEffect
        if (!d3Ready) return@LaunchedEffect
        val d3: dynamic = window.asDynamic().d3
        if (d3 == null || d3 == undefined) return@LaunchedEffect

        val svg = d3.select(svgEl)

        if (runtime.rootGroup == null) {
            svg.selectAll("*").remove()
            val g = svg.append("g")
            runtime.rootGroup = g

            val zoom = d3.zoom()
                .scaleExtent(arrayOf(0.1, 4.0))
                .on("zoom") { event: dynamic ->
                    g.attr("transform", event.transform)
                }
            svg.call(zoom)

            g.append("g").attr("class", "links-layer")
            g.append("g").attr("class", "nodes-layer")
        }

        val g = runtime.rootGroup
        val nodesList = mutableListOf<dynamic>()
        val linksList = mutableListOf<dynamic>()
        val nodeMap = mutableMapOf<String, dynamic>()

        fun friendBanCount(steamId: String): Int {
            return friendsOfFriends[steamId].orEmpty()
                .count { it.bans.vacBanned || it.bans.numberOfGameBans > 0 }
        }

        fun createOrUpdateNode(
            id: String,
            name: String,
            vacBanned: Boolean,
            gameBans: Int,
            fBanCount: Int,
            isCenter: Boolean,
            depth: Int,
            totalFriends: Int,
        ): dynamic {
            val existing = runtime.nodesById[id]
            val node: dynamic = js("{}")
            node.id = id
            node.name = name
            node.vacBanned = vacBanned
            node.gameBans = gameBans
            node.friendBanCount = fBanCount
            node.isCenter = isCenter
            node.depth = depth
            node.mutualFriendsCount = 0
            node.totalFriendCount = totalFriends
            if (existing != null) {
                node.x = existing.x
                node.y = existing.y
                node.vx = existing.vx
                node.vy = existing.vy
                node.fx = existing.fx
                node.fy = existing.fy
            }
            if (isCenter) {
                node.x = width / 2.0
                node.y = height / 2.0
                node.fx = width / 2.0
                node.fy = height / 2.0
            }
            return node
        }

        val centerNode = createOrUpdateNode(
            id = mainProfile.id64,
            name = mainProfile.persona,
            vacBanned = mainProfile.vacBanned,
            gameBans = mainProfile.gameBans,
            fBanCount = friends.count { it.bans.vacBanned || it.bans.numberOfGameBans > 0 },
            isCenter = true,
            depth = 0,
            totalFriends = friendCounts[mainProfile.id64] ?: friends.size,
        )
        nodesList.add(centerNode)
        nodeMap[mainProfile.id64] = centerNode

        friends.forEach { friend ->
            val node = createOrUpdateNode(
                id = friend.player.steamid,
                name = friend.player.personaname,
                vacBanned = friend.bans.vacBanned,
                gameBans = friend.bans.numberOfGameBans,
                fBanCount = friendBanCount(friend.player.steamid),
                isCenter = false,
                depth = 1,
                totalFriends = friendCounts[friend.player.steamid] ?: 0,
            )
            nodesList.add(node)
            nodeMap[friend.player.steamid] = node
            val link: dynamic = js("{}")
            link.source = centerNode
            link.target = node
            linksList.add(link)
        }

        val addedFoF = mutableSetOf<String>()
        friendsOfFriends.forEach { (parentId, fofList) ->
            fofList.forEach { fof ->
                val fofId = fof.player.steamid
                if (!nodeMap.containsKey(fofId) && !addedFoF.contains(fofId)) {
                    val node = createOrUpdateNode(
                        id = fofId,
                        name = fof.player.personaname,
                        vacBanned = fof.bans.vacBanned,
                        gameBans = fof.bans.numberOfGameBans,
                        fBanCount = 0,
                        isCenter = false,
                        depth = 2,
                        totalFriends = friendCounts[fofId] ?: 0,
                    )
                    nodesList.add(node)
                    nodeMap[fofId] = node
                    addedFoF.add(fofId)
                }
                val parentNode = nodeMap[parentId]
                val targetNode = nodeMap[fofId]
                if (parentNode != null && targetNode != null) {
                    val link: dynamic = js("{}")
                    link.source = parentNode
                    link.target = targetNode
                    linksList.add(link)
                }
            }
        }

        // Single O(E) pass over links to compute depth-2 mutual friend counts and root connectivity
        val mutualCounts = HashMap<String, Int>()
        val connectedToRootIds = HashSet<String>()
        for (link in linksList) {
            val s = link.source
            val t = link.target
            val sId = s.id as String
            val tId = t.id as String
            val sDepth = s.depth as Int
            val tDepth = t.depth as Int
            if (tDepth == 2 && sDepth == 1) {
                mutualCounts[tId] = (mutualCounts[tId] ?: 0) + 1
            } else if (sDepth == 2 && tDepth == 1) {
                mutualCounts[sId] = (mutualCounts[sId] ?: 0) + 1
            }
            if (s.isCenter == true) connectedToRootIds.add(tId)
            if (t.isCenter == true) connectedToRootIds.add(sId)
        }

        val leafFoFIds = HashSet<String>()
        for (node in nodesList) {
            if (node.depth == 2) {
                val id = node.id as String
                node.mutualFriendsCount = mutualCounts[id] ?: 0
                val hasBans = (node.vacBanned == true) || ((node.gameBans as Int) > 0)
                if (id !in connectedToRootIds && !hasBans) {
                    leafFoFIds.add(id)
                }
            }
        }

        val filteredNodes = nodesList.filter { !leafFoFIds.contains(it.id as String) }
        val filteredLinks = linksList.filter { link ->
            !leafFoFIds.contains(link.source.id as String) && !leafFoFIds.contains(link.target.id as String)
        }

        val depth1Nodes = filteredNodes.filter { it.depth == 1 }
        depth1Nodes.forEachIndexed { index, node ->
            if (node.x == null || node.y == null) {
                val angle = (index.toDouble() / depth1Nodes.size.coerceAtLeast(1)) * 2.0 * PI
                val radius = 200.0
                node.x = width / 2.0 + radius * cos(angle)
                node.y = height / 2.0 + radius * sin(angle)
            }
        }

        val sortedNodes = filteredNodes.sortedWith { a, b ->
            val depthDiff = (b.depth as Int) - (a.depth as Int)
            if (depthDiff != 0) return@sortedWith depthDiff
            val aBanned = (a.vacBanned == true) || ((a.gameBans as Int) > 0)
            val bBanned = (b.vacBanned == true) || ((b.gameBans as Int) > 0)
            if (aBanned != bBanned) return@sortedWith if (aBanned) 1 else -1
            (a.friendBanCount as Int) - (b.friendBanCount as Int)
        }

        fun opacityMult(d: Int): Double = log10(-d / 2.5 + 1.0) + 1.0
        fun calculateNodeSize(d: dynamic): Double {
            val total = (d.totalFriendCount as Int)
            val boost = if (total > 0) sqrt(total.toDouble()) else 0.0
            return (5.0 + boost) * 2.0
        }

        fun distPerMutual(mutuals: Int): Double {
            val capped = min(mutuals, 5)
            return 24.0 * 5.0 - (capped * 24.0)
        }

        val distCalc: (dynamic) -> Double = { d ->
            val s = d.source
            val t = d.target
            when {
                s.depth == 1 && t.depth == 1 -> 0.0
                s.depth == 2 && t.depth == 1 -> 0.0
                s.depth == 1 && t.depth == 2 -> -80.0
                s.isCenter == true -> distPerMutual(t.mutualFriendsCount as Int)
                else -> -80.0
            }
        }

        val forceCalc: (dynamic) -> Double = { d ->
            when (d.depth as Int) {
                0 -> 0.0
                1 -> 4.0 * distPerMutual(d.mutualFriendsCount as Int)
                else -> 280.0
            }
        }

        val linkSel = g.select(".links-layer")
            .selectAll("line")
            .data(filteredLinks.toTypedArray()) { d: dynamic -> "${d.source.id}-${d.target.id}" }
            .join(
                { enter: dynamic ->
                    enter.append("line")
                        .attr("class", "network-link")
                        .attr("stroke", "#94a3b8")
                        .attr("stroke-opacity", 0.3)
                        .attr("stroke-width", 1)
                },
                { update: dynamic -> update },
                { exit: dynamic -> exit.remove() },
            )

        val nodeSel = g.select(".nodes-layer")
            .selectAll("circle")
            .data(sortedNodes.toTypedArray()) { d: dynamic -> d.id }
            .join(
                { enter: dynamic ->
                    enter.append("circle")
                        .attr("class", "network-node")
                        .style("cursor", "pointer")
                        .attr("r", 0)
                        .call { sel: dynamic ->
                            sel.transition().duration(300).attr("r") { d: dynamic -> calculateNodeSize(d) }
                        }
                },
                { update: dynamic ->
                    update.transition().duration(300).attr("r") { d: dynamic -> calculateNodeSize(d) }
                },
                { exit: dynamic ->
                    exit.transition().duration(300).attr("r", 0).remove()
                },
            )
            .attr("fill") { d: dynamic ->
                when {
                    d.isCenter == true -> "#ffffff"
                    d.vacBanned == true -> "rgba(244, 63, 94, 0.8)"
                    (d.gameBans as Int) > 0 -> "rgba(245, 158, 11, 0.8)"
                    else -> "rgba(16, 185, 129, ${opacityMult(d.depth as Int)})"
                }
            }
            .attr("stroke") { d: dynamic ->
                when {
                    d.vacBanned == true -> "#fda4af"
                    (d.gameBans as Int) > 0 -> "#fcd34d"
                    d.isCenter == true -> "#66c0f4"
                    else -> "rgba(110, 231, 183, ${opacityMult(d.depth as Int)})"
                }
            }
            .attr("stroke-width") { d: dynamic ->
                when {
                    d.isCenter == true -> 3
                    d.vacBanned == true || (d.gameBans as Int) > 0 -> 2
                    else -> 1.5
                }
            }

        nodeSel
            .on("mouseover") { event: dynamic, d: dynamic ->
                val banStatus = when {
                    d.vacBanned == true -> "VAC Banned"
                    (d.gameBans as Int) > 0 -> "${d.gameBans} Game Ban(s)"
                    else -> "No Bans"
                }
                val fBans = d.friendBanCount as Int
                val friendInfo = if (fBans > 0) "$fBans friends with bans" else "No banned friends"
                val depthLabel = when (d.depth as Int) {
                    0 -> "Root"
                    1 -> "Friend"
                    else -> "Friend of Friend"
                }
                tooltip = TooltipState(
                    visible = true,
                    x = (event.pageX as Number).toInt(),
                    y = (event.pageY as Number).toInt(),
                    content = "${d.name}\n$banStatus\n$friendInfo\nTotal Friends: ${d.totalFriendCount}\nMutual Friends With Root: ${d.mutualFriendsCount}\nDepth: $depthLabel",
                )
                linkSel.attr("stroke-opacity") { l: dynamic ->
                    if (l.source.id == d.id || l.target.id == d.id) 0.8 else 0.1
                }.attr("stroke-width") { l: dynamic ->
                    if (l.source.id == d.id || l.target.id == d.id) 2 else 1
                }
            }
            .on("mouseout") { _: dynamic, _: dynamic ->
                tooltip = TooltipState()
                linkSel.attr("stroke-opacity", 0.3).attr("stroke-width", 1)
            }
            .on("mousemove") { event: dynamic, _: dynamic ->
                val el = runtime.tooltipElement
                if (el != null) {
                    val x = (event.pageX as Number).toInt()
                    val y = (event.pageY as Number).toInt()
                    el.style.left = "${x + 10}px"
                    el.style.top = "${y + 10}px"
                }
            }

        if (runtime.simulation == null) {
            runtime.simulation = d3.forceSimulation(filteredNodes.toTypedArray())
                .force("link", d3.forceLink(filteredLinks.toTypedArray()).id { d: dynamic -> d.id }.distance(distCalc))
                .force("charge", d3.forceManyBody().strength(-150))
                .force("center", d3.forceCenter(width / 2.0, height / 2.0))
                .force("collision", d3.forceCollide().radius { d: dynamic -> calculateNodeSize(d) + 2.0 })
                .force(
                    "radial",
                    d3.forceRadial(forceCalc, width / 2.0, height / 2.0)
                        .strength { d: dynamic -> if (d.depth == 2) 0.3 else 0.6 },
                )
        } else {
            val sim = runtime.simulation
            sim.nodes(filteredNodes.toTypedArray())
            sim.force("link", d3.forceLink(filteredLinks.toTypedArray()).id { d: dynamic -> d.id }.distance(distCalc))
            sim.force("center", d3.forceCenter(width / 2.0, height / 2.0))
            sim.force(
                "radial",
                d3.forceRadial(forceCalc, width / 2.0, height / 2.0)
                    .strength { d: dynamic -> if (d.depth == 2) 0.3 else 0.6 },
            )
            sim.alpha(0.3).restart()
        }

        val sim = runtime.simulation
        sim.on("tick") {
            linkSel
                .attr("x1") { d: dynamic -> d.source.x }
                .attr("y1") { d: dynamic -> d.source.y }
                .attr("x2") { d: dynamic -> d.target.x }
                .attr("y2") { d: dynamic -> d.target.y }
            nodeSel
                .attr("cx") { d: dynamic -> d.x }
                .attr("cy") { d: dynamic -> d.y }
        }

        val drag = d3.drag()
            .on("start") { event: dynamic, d: dynamic ->
                if (!event.active) sim.alphaTarget(0.3).restart()
                if (d.isCenter != true) {
                    d.fx = d.x
                    d.fy = d.y
                }
            }
            .on("drag") { event: dynamic, d: dynamic ->
                if (d.isCenter != true) {
                    d.fx = event.x
                    d.fy = event.y
                }
            }
            .on("end") { event: dynamic, d: dynamic ->
                if (!event.active) sim.alphaTarget(0)
                if (d.isCenter != true) {
                    d.fx = null
                    d.fy = null
                }
            }
        nodeSel.call(drag)

        runtime.nodesById.clear()
        runtime.nodesById.putAll(nodeMap)
    }

    Div(attrs = { classes("sb-network-root") }) {
        Div(attrs = { classes("sb-network-header") }) {
            Div {
                H2(attrs = { classes("sb-friends-title") }) { Text("Friends Network") }
                P(attrs = { classes("sb-subtitle") }) {
                    Text("${mainProfile.persona}'s network (depth 2)")
                }
            }
            Button(
                attrs = {
                    type(ButtonType.Button)
                    classes("m3-icon-btn", "m3-tonal", responsive.densityClass)
                    attr("aria-label", "Close")
                    onClick { onClose() }
                },
            ) {
                MaterialIcon(MaterialIconPaths.CLOSE, sizePx = 20)
            }
        }

        Div(attrs = { classes("m3-card", "sb-network-legend") }) {
            Div(attrs = { style { property("font-weight", "600") } }) { Text("Legend") }
            Div(attrs = { classes("sb-network-legend-row") }) {
                Div(
                    attrs = {
                        classes("sb-legend-dot")
                        style {
                            property("background", "rgba(244, 63, 94, 0.85)")
                            property("border", "2px solid #fda4af")
                        }
                    },
                )
                Span { Text("VAC Banned") }
            }
            Div(attrs = { classes("sb-network-legend-row") }) {
                Div(
                    attrs = {
                        classes("sb-legend-dot")
                        style {
                            property("background", "rgba(245, 158, 11, 0.85)")
                            property("border", "2px solid #fcd34d")
                        }
                    },
                )
                Span { Text("Game Banned") }
            }
            Div(attrs = { classes("sb-network-legend-row") }) {
                Div(
                    attrs = {
                        classes("sb-legend-dot")
                        style {
                            property("background", "rgba(16, 185, 129, 0.25)")
                            property("border", "2px solid #6ee7b7")
                        }
                    },
                )
                Span { Text("No Bans") }
            }
            Div(
                attrs = {
                    style {
                        property("margin-top", "0.5rem")
                        property("padding-top", "0.375rem")
                        property("border-top", "1px solid var(--md-sys-color-outline-variant)")
                        property("font-size", "0.75rem")
                        property("color", "var(--md-sys-color-on-surface-variant)")
                    }
                },
            ) {
                Text("Size = total friend count")
            }
        }

        if (tooltip.visible) {
            Div(
                attrs = {
                    classes("m3-card", "sb-network-tooltip")
                    style {
                        property("left", "${tooltip.x + 10}px")
                        property("top", "${tooltip.y + 10}px")
                    }
                    ref { el ->
                        runtime.tooltipElement = el
                        onDispose { runtime.tooltipElement = null }
                    }
                },
            ) {
                Text(tooltip.content)
            }
        }

        Svg(
            attrs = {
                attr("width", width.toString())
                attr("height", height.toString())
                style {
                    property("position", "absolute")
                    property("inset", "0")
                }
                ref { el ->
                    svgElement = el
                    onDispose { svgElement = null }
                }
            },
        )
    }
}
