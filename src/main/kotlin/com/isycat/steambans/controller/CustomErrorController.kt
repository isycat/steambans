package com.isycat.steambans.controller

import jakarta.servlet.RequestDispatcher
import jakarta.servlet.http.HttpServletRequest
import org.springframework.boot.web.servlet.error.ErrorController
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.RequestMapping

@Controller
class CustomErrorController : ErrorController {

    @RequestMapping("/error", produces = [MediaType.TEXT_HTML_VALUE])
    fun handleError(request: HttpServletRequest): ResponseEntity<String> {
        val status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)
        val statusCode = status?.toString()?.toIntOrNull() ?: 500
        val errorTitle = when (statusCode) {
            404 -> "404 - Page Not Found"
            403 -> "403 - Forbidden"
            500 -> "500 - Internal Server Error"
            else -> "$statusCode - Error"
        }
        val errorDescription = when (statusCode) {
            404 -> "The page you're looking for doesn't exist."
            403 -> "You don't have permission to access this resource."
            500 -> "Something went wrong on our end."
            else -> "An unexpected error occurred."
        }
        
        val html = """
            <!DOCTYPE html>
            <html lang="en" class="dark">
            <head>
                <meta charset="UTF-8"/>
                <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                <title>$errorTitle</title>
                <link rel="icon" type="image/svg+xml" href="/favicon.svg">
                <link rel="icon" type="image/x-icon" href="/favicon.ico">
                <style>
                    * {
                        margin: 0;
                        padding: 0;
                        box-sizing: border-box;
                    }
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
                        background: #0f172a;
                        color: #e2e8f0;
                        display: flex;
                        align-items: center;
                        justify-content: center;
                        min-height: 100vh;
                        padding: 1rem;
                    }
                    .error-container {
                        text-align: center;
                        max-width: 600px;
                    }
                    .error-code {
                        font-size: 6rem;
                        font-weight: bold;
                        color: #60a5fa;
                        line-height: 1;
                        margin-bottom: 1rem;
                    }
                    .error-title {
                        font-size: 1.5rem;
                        font-weight: 600;
                        margin-bottom: 0.75rem;
                        color: #f1f5f9;
                    }
                    .error-description {
                        font-size: 1.125rem;
                        color: #94a3b8;
                        margin-bottom: 2rem;
                        line-height: 1.6;
                    }
                    .home-link {
                        display: inline-block;
                        padding: 0.75rem 2rem;
                        background: #3b82f6;
                        color: white;
                        text-decoration: none;
                        border-radius: 0.5rem;
                        font-weight: 500;
                        transition: background 0.2s;
                    }
                    .home-link:hover {
                        background: #2563eb;
                    }
                    @media (prefers-color-scheme: light) {
                        html:not(.dark) body {
                            background: #f8fafc;
                            color: #1e293b;
                        }
                        html:not(.dark) .error-code {
                            color: #3b82f6;
                        }
                        html:not(.dark) .error-title {
                            color: #0f172a;
                        }
                        html:not(.dark) .error-description {
                            color: #475569;
                        }
                    }
                </style>
                <script>
                    // Set initial theme early to avoid flash and default to dark
                    (function () {
                        try {
                            const stored = localStorage.getItem('theme');
                            if (stored === 'light') {
                                document.documentElement.classList.remove('dark');
                            } else {
                                document.documentElement.classList.add('dark');
                            }
                        } catch (e) {
                            document.documentElement.classList.add('dark');
                        }
                    })();
                </script>
            </head>
            <body>
                <div class="error-container">
                    <div class="error-code">$statusCode</div>
                    <h1 class="error-title">${errorTitle.substringAfter(" - ")}</h1>
                    <p class="error-description">$errorDescription</p>
                    <a href="/" class="home-link">Go to Home</a>
                </div>
            </body>
            </html>
        """.trimIndent()
        
        return ResponseEntity
            .status(HttpStatus.valueOf(statusCode))
            .contentType(MediaType.TEXT_HTML)
            .body(html)
    }
}
