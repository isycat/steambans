package com.isycat.steambans.controller

import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class IndexController {

    @GetMapping("/{path:[^\\.]*}")
    fun forward(response: HttpServletResponse): String {
        // Prevent browser caching of index.html to ensure users get fresh updates
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate")
        response.setHeader("Pragma", "no-cache")
        response.setDateHeader("Expires", 0)
        return "forward:/index.html"
    }
}
