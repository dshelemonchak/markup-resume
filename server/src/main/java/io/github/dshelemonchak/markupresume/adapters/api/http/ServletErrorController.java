package io.github.dshelemonchak.markupresume.adapters.api.http;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Errors that never reached a controller, which the servlet container dispatches to {@code /error}: a failure in a
 * filter, or a {@code sendError} from Spring itself. Being an ErrorController, this replaces Spring's own, whose
 * body carries a timestamp and the path.
 */
@RestController
class ServletErrorController implements ErrorController {

    @RequestMapping("/error")
    ResponseEntity<Object> error(HttpServletRequest request) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        return JsonErrors.response(status instanceof Integer code ? code : HttpStatus.INTERNAL_SERVER_ERROR.value());
    }
}
