package team.anonyms.stockcalculator.riskmetricservice.controller.server;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.vertx.core.http.HttpServerRequest;
import jakarta.persistence.EntityNotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.ErrorMessage;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.exception.InvalidInputException;

import java.util.Objects;
import java.util.UUID;

/**
 * Answers every failed request with {@link ErrorMessage} as JSON. Without the mappers of JAX-RS errors, unreadable
 * bodies and unexpected exceptions Quarkus answers them with an empty body or with an HTML or text page.
 * Requests no endpoint matches are answered by {@link RouterErrorHandler}.
 */
@Slf4j
@SuppressWarnings(value = {"unused"})
public class GlobalExceptionHandler {
    private static final String CHECK_API_DOCS = "Please, check the request in the API docs: /q/swagger-ui";

    @ServerExceptionMapper(EntityNotFoundException.class)
    public RestResponse<ErrorMessage> handleEntityNotFoundException(EntityNotFoundException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return error(
                Response.Status.NOT_FOUND,
                e.getMessage(),
                "Please, try to get the actual entity ID before sending this request"
        ).build();
    }

    @ServerExceptionMapper(EntityAlreadyExistsException.class)
    public RestResponse<ErrorMessage> handleEntityAlreadyExistsException(EntityAlreadyExistsException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return error(
                Response.Status.CONFLICT,
                e.getMessage(),
                "Please, try to change the fields of the entity"
        ).build();
    }

    /**
     * Input a user can fix, e.g. an ISIN with a typo or a position size of 0
     */
    @ServerExceptionMapper(InvalidInputException.class)
    public RestResponse<ErrorMessage> handleInvalidInputException(InvalidInputException e, HttpServerRequest request) {
        log.atWarn()
                .setMessage("Input of the request is not valid")
                .addKeyValue("method", request.method())
                .addKeyValue("path", request.path())
                .addKeyValue("reason", e.getMessage())
                .log();

        return error(Response.Status.BAD_REQUEST, e.getMessage(), e.getProbableSolution()).build();
    }

    @ServerExceptionMapper(IdorException.class)
    public RestResponse<ErrorMessage> handleIdorException(IdorException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return error(
                Response.Status.FORBIDDEN,
                e.getMessage(),
                "You do not have access to that resource"
        ).build();
    }

    /**
     * Errors found by JAX-RS, mostly before an endpoint is called: e.g. 405 for a wrong method, 415 for a wrong
     * Content-Type, a parameter that cannot be converted
     */
    @ServerExceptionMapper(WebApplicationException.class)
    public RestResponse<ErrorMessage> handleWebApplicationException(
            WebApplicationException e,
            HttpServerRequest request
    ) {
        // Quarkus wraps a body that is not JSON at all, e.g. an ID without quotes, into 400
        if (e.getCause() instanceof JsonProcessingException jsonProcessingException) {
            return handleUnreadableBody(jsonProcessingException, request);
        }

        Response response = e.getResponse();
        String endpoint = endpointOf(request);

        log.atWarn()
                .setMessage("Request is rejected")
                .addKeyValue("status", response.getStatus())
                .addKeyValue("method", request.method())
                .addKeyValue("path", request.path())
                .addKeyValue("reason", e.getCause() != null ? e.getCause().toString() : e.getMessage())
                .log();

        // JAX-RS answers a query or a path parameter that cannot be converted, e.g. scenarioId=undefined, with 404
        if (response.getStatus() == 404 && e.getCause() != null) {
            return error(
                    Response.Status.BAD_REQUEST,
                    "Parameter of the request is not valid: " + messageOf(e.getCause()) + "; " + endpoint,
                    "Please, send IDs as UUIDs and numbers as numbers"
            ).build();
        }

        RestResponse.ResponseBuilder<ErrorMessage> errorResponse = switch (response.getStatus()) {
            case 400 -> error(response.getStatusInfo(), "Request is not valid: " + e.getMessage(), CHECK_API_DOCS);
            case 404 -> error(response.getStatusInfo(), "Endpoint is not found; " + endpoint, CHECK_API_DOCS);
            case 405 -> error(
                    response.getStatusInfo(),
                    "Method is not allowed for the path; " + endpoint,
                    "Please, check the method in the API docs: e.g. a calculation is started by POST, its results are "
                            + "got by GET"
            );
            case 406 -> error(
                    response.getStatusInfo(),
                    "Response can be sent only as JSON; accept=" + headerOf(request, HttpHeaders.ACCEPT),
                    "Please, accept application/json"
            );
            case 415 -> error(
                    response.getStatusInfo(),
                    "Content-Type of the request is not supported; contentType="
                            + headerOf(request, HttpHeaders.CONTENT_TYPE) + "; " + endpoint,
                    "Please, send the body as JSON with Content-Type: application/json"
            );
            default -> error(
                    response.getStatusInfo(),
                    "Request cannot be handled: " + e.getMessage() + "; " + endpoint,
                    CHECK_API_DOCS
            );
        };

        String allowedMethods = response.getHeaderString(HttpHeaders.ALLOW);
        if (allowedMethods != null) {
            errorResponse.header(HttpHeaders.ALLOW, allowedMethods);
        }

        return errorResponse.build();
    }

    /**
     * The body is not JSON, e.g. an ID without quotes, or does not match its type, e.g. an object is sent instead of
     * an ID
     */
    @ServerExceptionMapper({JsonParseException.class, MismatchedInputException.class})
    public RestResponse<ErrorMessage> handleUnreadableBody(JsonProcessingException e, HttpServerRequest request) {
        log.atWarn()
                .setMessage("Body of the request cannot be read")
                .addKeyValue("method", request.method())
                .addKeyValue("path", request.path())
                .addKeyValue("reason", e.getOriginalMessage())
                .log();

        return error(
                Response.Status.BAD_REQUEST,
                "Body of the request cannot be read: " + e.getOriginalMessage() + "; " + endpointOf(request),
                "Please, send the body as JSON of the type from the API docs: e.g. an ID is sent as a JSON string "
                        + "\"3fa85f64-5717-4562-b3fc-2c963f66afa6\""
        ).build();
    }

    /**
     * Any other exception is a bug of the service: its stack trace is logged with the ID the client gets.
     * {@link InvalidDefinitionException} is listed because Quarkus maps it itself with an empty body, e.g. when a
     * response cannot be serialized in the native image.
     */
    @ServerExceptionMapper({Exception.class, InvalidDefinitionException.class})
    public RestResponse<ErrorMessage> handleUnexpectedException(Exception e, HttpServerRequest request) {
        String errorId = UUID.randomUUID().toString();

        log.atError()
                .setMessage("Request has failed")
                .addKeyValue("errorId", errorId)
                .addKeyValue("method", request.method())
                .addKeyValue("path", request.path())
                .setCause(e)
                .log();

        return error(
                Response.Status.INTERNAL_SERVER_ERROR,
                "Internal error of the risk service; errorId=" + errorId,
                "Please, resend the request later. If the error repeats, send the errorId to the developers"
        ).build();
    }

    private static RestResponse.ResponseBuilder<ErrorMessage> error(
            Response.StatusType status,
            String message,
            String probableSolution
    ) {
        return RestResponse.ResponseBuilder.create(status, new ErrorMessage(message, probableSolution))
                // JSON even if a browser asks for HTML
                .type(MediaType.APPLICATION_JSON_TYPE);
    }

    private static String endpointOf(HttpServerRequest request) {
        return "method=" + request.method() + "; path=" + request.path();
    }

    private static String headerOf(HttpServerRequest request, String name) {
        return Objects.requireNonNullElse(request.getHeader(name), "none");
    }

    private static String messageOf(Throwable throwable) {
        return throwable.getMessage() != null ? throwable.getMessage() : throwable.getClass().getSimpleName();
    }
}
