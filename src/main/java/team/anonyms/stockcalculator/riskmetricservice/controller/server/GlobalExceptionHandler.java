package team.anonyms.stockcalculator.riskmetricservice.controller.server;

import jakarta.persistence.EntityNotFoundException;
import jakarta.ws.rs.core.Response;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.ErrorMessage;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;

@Slf4j
@SuppressWarnings(value = {"unused"})
public class GlobalExceptionHandler {
    @ServerExceptionMapper(EntityNotFoundException.class)
    public RestResponse<ErrorMessage> handleEntityNotFoundException(EntityNotFoundException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return RestResponse.ResponseBuilder.create(
                Response.Status.NOT_FOUND,
                new ErrorMessage(
                        e.getMessage(),
                        "Please, try to get the actual entity ID before sending this request"
                )
        ).build();
    }

    @ServerExceptionMapper(EntityAlreadyExistsException.class)
    public RestResponse<ErrorMessage> handleEntityAlreadyExistsException(EntityAlreadyExistsException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return RestResponse.ResponseBuilder.create(
                Response.Status.CONFLICT,
                new ErrorMessage(
                        e.getMessage(),
                        "Please, try to change the fields of the entity"
                )
        ).build();
    }

    @ServerExceptionMapper(IdorException.class)
    public RestResponse<ErrorMessage> handleIdorException(IdorException e) {
        log.atError()
                .setMessage(e.getMessage())
                .log();

        return RestResponse.ResponseBuilder.create(
                Response.Status.FORBIDDEN,
                new ErrorMessage(
                        e.getMessage(),
                        "You do not have access to that resource"
                )
        ).build();
    }
}
