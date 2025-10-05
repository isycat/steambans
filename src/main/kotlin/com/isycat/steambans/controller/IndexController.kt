package com.isycat.steambans.controller

import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class IndexController {

    @GetMapping("/{path:[^\\.]*}")
    fun forward(): String {
        return "forward:/index.html"
    }
}
