package com.isycat.steambans.controller

import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
@Profile("prod", "test", "mock")
class IndexController {

    @GetMapping("/{path:[^\\.]*}", "/{path1:[^\\.]*}/{path2:[^\\.]*}")
    fun forward(response: HttpServletResponse): String {
        // Prevent caching to ensure users always get the latest version
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate")
        return "forward:/index.html"
    }
}

