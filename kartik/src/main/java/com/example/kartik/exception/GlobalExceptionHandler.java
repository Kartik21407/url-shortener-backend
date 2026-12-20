package com.example.kartik.exception;

import com.example.kartik.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<?> handleNotFoundException(ResourceNotFoundException ex, HttpServletRequest request) {
        if (isBrowserRedirectRequest(request)) {
            String html = buildBrandedStatusPage(
                    "404",
                    "Link Not Found",
                    "This short link does not exist or may have been deleted by its owner."
            );
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
                    .body(html);
        }

        ErrorResponse errorResponse = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.NOT_FOUND.value(),
                "Not Found",
                ex.getMessage(),
                request.getRequestURI()
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(ExpiredLinkException.class)
    public ResponseEntity<?> handleExpiredLinkException(ExpiredLinkException ex, HttpServletRequest request) {
        if (isBrowserRedirectRequest(request)) {
            String html = buildBrandedStatusPage(
                    "410",
                    "This Link Has Expired",
                    "The owner set an expiration date on this short link, so it is no longer active."
            );
            return ResponseEntity.status(HttpStatus.GONE)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
                    .body(html);
        }

        ErrorResponse errorResponse = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.GONE.value(),
                "Gone",
                ex.getMessage(),
                request.getRequestURI()
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.GONE);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex, HttpServletRequest request) {
        ErrorResponse errorResponse = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                ex.getMessage(),
                request.getRequestURI()
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String errorMessage = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));

        ErrorResponse errorResponse = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Validation Error",
                errorMessage,
                request.getRequestURI()
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGlobalException(Exception ex, HttpServletRequest request) {
        ex.printStackTrace();
        ErrorResponse errorResponse = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "Internal Server Error",
                "An unexpected error occurred on the server",
                request.getRequestURI()
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private boolean isBrowserRedirectRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/api/")) {
            return false;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private String buildBrandedStatusPage(String code, String title, String description) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>%s - LinkPulse</title>
                    <style>
                        * { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, 'Inter', sans-serif; }
                        body {
                            min-height: 100vh;
                            display: flex;
                            align-items: center;
                            justify-content: center;
                            padding: 24px;
                            background: radial-gradient(circle at 80%% 20%%, rgba(56,189,248,0.14), transparent 40%%), #0b1120;
                            color: #f8fafc;
                        }
                        .card {
                            max-width: 440px;
                            width: 100%%;
                            background: #161f33;
                            border: 1px solid #26334d;
                            border-radius: 18px;
                            padding: 36px 30px;
                            text-align: center;
                            box-shadow: 0 24px 50px rgba(0,0,0,0.45);
                        }
                        .badge {
                            display: inline-block;
                            padding: 6px 14px;
                            border-radius: 999px;
                            font-size: 13px;
                            font-weight: 700;
                            background: rgba(239,68,68,0.14);
                            color: #f87171;
                            margin-bottom: 16px;
                        }
                        h1 { font-size: 24px; margin-bottom: 10px; }
                        p { font-size: 14px; color: #94a3b8; line-height: 1.6; margin-bottom: 24px; }
                        .btn {
                            display: inline-block;
                            background: linear-gradient(135deg, #38bdf8, #0284c7);
                            color: #08101e;
                            text-decoration: none;
                            font-weight: 600;
                            font-size: 14px;
                            padding: 12px 22px;
                            border-radius: 10px;
                        }
                    </style>
                </head>
                <body>
                    <div class="card">
                        <span class="badge">HTTP %s</span>
                        <h1>%s</h1>
                        <p>%s</p>
                        <a href="https://url-shortener-frontend-bay-kappa.vercel.app/" class="btn">Create a New Link on LinkPulse</a>
                    </div>
                </body>
                </html>
                """.formatted(title, code, title, description);
    }
}
