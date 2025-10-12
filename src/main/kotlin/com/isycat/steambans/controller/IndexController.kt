package com.isycat.steambans.controller

import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
@Profile("prod", "test")
class IndexController {

    @GetMapping("/{path:[^\\.]*}")
    fun forward(response: HttpServletResponse): String {
        // Allow caching but require revalidation with server using ETags/Last-Modified
        // This enables efficient caching while ensuring cache is invalidated on changes
        response.setHeader("Cache-Control", "max-age=0, must-revalidate")
        return "forward:/index.html"
    }
}

