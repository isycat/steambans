package com.isycat.steambans.frontend.data

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CompletableDeferred
import org.w3c.dom.HTMLScriptElement

/**
 * Lazily loads `/d3.min.js` on demand so the main profile checker page avoids
 * downloading the ~280 KB D3 bundle unless the user visits `/network/{steamid}`.
 */
object D3Loader {
    private const val D3_SCRIPT_SRC = "/d3.min.js"
    private var inFlightLoad: CompletableDeferred<Unit>? = null

    fun isLoaded(): Boolean {
        val d3: dynamic = window.asDynamic().d3
        return d3 != null && d3 != undefined
    }

    suspend fun ensureLoaded() {
        if (isLoaded()) return

        inFlightLoad?.let { existing ->
            existing.await()
            return
        }

        val deferred = CompletableDeferred<Unit>()
        inFlightLoad = deferred

        val existingScript = document.querySelector("script[data-d3-runtime='true']")
        if (existingScript != null) {
            if (isLoaded()) {
                deferred.complete(Unit)
                return
            }
            existingScript.addEventListener("load", {
                deferred.complete(Unit)
            })
            existingScript.addEventListener("error", {
                inFlightLoad = null
                deferred.completeExceptionally(IllegalStateException("Failed to load $D3_SCRIPT_SRC"))
            })
            deferred.await()
            return
        }

        val script = document.createElement("script") as HTMLScriptElement
        script.src = D3_SCRIPT_SRC
        script.async = true
        script.setAttribute("data-d3-runtime", "true")
        script.onload = {
            deferred.complete(Unit)
        }
        script.onerror = { _, _, _, _, _ ->
            inFlightLoad = null
            deferred.completeExceptionally(IllegalStateException("Failed to load $D3_SCRIPT_SRC"))
        }
        val parent = document.head ?: document.body
            ?: throw IllegalStateException("Document not ready to load $D3_SCRIPT_SRC")
        parent.appendChild(script)
        deferred.await()
    }
}
