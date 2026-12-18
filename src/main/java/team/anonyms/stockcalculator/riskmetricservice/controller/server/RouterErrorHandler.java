package team.anonyms.stockcalculator.riskmetricservice.controller.server;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vertx.core.http.HttpHeaders;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.ErrorMessage;

/**
 * Answers requests no endpoint matches with {@link ErrorMessage} as JSON, e.g. a calculation path opened in a browser.
 * Vert.x answers them itself after the REST endpoints have not matched: with an HTML page for 404 and an empty body
 * for 405.
 */
@ApplicationScoped
@RequiredArgsConstructor
public class RouterErrorHandler {
    private static final String CHECK_API_DOCS = "Please, check the path and the method of the request in the API docs: "
            + "/q/swagger-ui";

    private final ObjectMapper objectMapper;

    void registerErrorHandlers(@Observes Router router) {
        router.errorHandler(404, context -> send(context, "Endpoint is not found; " + endpointOf(context)));
        router.errorHandler(405, context -> send(context, "Method is not allowed for the path; " + endpointOf(context)));
    }

    private void send(RoutingContext context, String message) {
        String body;
        try {
            body = objectMapper.writeValueAsString(new ErrorMessage(message, CHECK_API_DOCS));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Error message cannot be serialized", e);
        }

        context.response()
                .setStatusCode(context.statusCode())
                .putHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                .end(body);
    }

    private static String endpointOf(RoutingContext context) {
        return "method=" + context.request().method() + "; path=" + context.normalizedPath();
    }
}
