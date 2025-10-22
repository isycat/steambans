package com.isycat.steambans.controller

import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
@Profile("prod", "test", "mock")
class IndexController {

    @GetMapping("/{path:[^\\.]*}")
    fun forwardSingleLevel(response: HttpServletResponse): String {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate")
        return "forward:/index.html"
    }

    @GetMapping("/{path1:[^\\.]*}/{path2:[^\\.]*}")
    fun forwardTwoLevel(response: HttpServletResponse): String {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate")
        return "forward:/index.html"
    }

    @GetMapping("/{path1:[^\\.]*}/{path2:[^\\.]*}/")
    fun forwardTwoLevelWithTrailingSlash(response: HttpServletResponse): String {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate")
        return "forward:/index.html"
    }
}

