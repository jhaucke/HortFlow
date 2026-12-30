package com.github.jhaucke;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;

@Path("/api/employees/{id}/monthly-working-time-targets")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class EmployeeMonthlyWorkingTimeTargetResource {

    @Inject
    Clock clock;

    @PUT
    @Transactional
    public Response putWithoutMonth(@PathParam("id") long id) {
        throw new BadRequestException();
    }

    @DELETE
    @Transactional
    public Response deleteWithoutMonth(@PathParam("id") long id) {
        throw new BadRequestException();
    }

    @PUT
    @Path("/{month}")
    @Transactional
    public Response put(
            @PathParam("id") long id,
            @PathParam("month") String month,
            @Valid @NotNull WeeklyHoursRequest request) {
        YearMonth currentMonth = YearMonth.now(clock);
        YearMonth selectedMonth = MonthlyWorkingTimeTargetResource.parseMonth(month);
        Employee employee = Employee.findById(id);
        if (employee == null) {
            throw new NotFoundException();
        }
        if (selectedMonth.isBefore(currentMonth)) {
            throw new BadRequestException();
        }
        MonthlyWorkingTimeTarget target = MonthlyWorkingTimeTarget.find(
                "employee = ?1 and targetMonth = ?2", employee, selectedMonth.toString())
                .firstResult();
        boolean created = target == null;
        if (target == null) {
            target = new MonthlyWorkingTimeTarget();
            target.employee = employee;
            target.targetMonth = selectedMonth.toString();
        }
        target.weeklyHours = request.weeklyHours();
        target.persist();
        return Response.status(created ? Response.Status.CREATED : Response.Status.OK)
                .entity(new TargetView(id, selectedMonth.toString(), target.weeklyHours))
                .build();
    }

    @DELETE
    @Path("/{month}")
    @Transactional
    public Response delete(@PathParam("id") long id, @PathParam("month") String month) {
        YearMonth currentMonth = YearMonth.now(clock);
        YearMonth selectedMonth = MonthlyWorkingTimeTargetResource.parseMonth(month);
        Employee employee = Employee.findById(id);
        if (employee == null) {
            throw new NotFoundException();
        }
        if (selectedMonth.isBefore(currentMonth)) {
            throw new BadRequestException();
        }
        MonthlyWorkingTimeTarget target = MonthlyWorkingTimeTarget.find(
                "employee = ?1 and targetMonth = ?2", employee, selectedMonth.toString())
                .firstResult();
        if (target != null) {
            target.delete();
        }
        return Response.noContent().build();
    }

    public record WeeklyHoursRequest(
            @NotNull
            @JsonDeserialize(using = ExactDecimalDeserializer.class)
            BigDecimal weeklyHours) {

        @AssertTrue
        public boolean isWeeklyHoursValid() {
            return weeklyHours != null
                    && weeklyHours.signum() >= 0
                    && weeklyHours.compareTo(BigDecimal.valueOf(50)) <= 0
                    && weeklyHours.stripTrailingZeros().scale() <= 2;
        }
    }

    public static class ExactDecimalDeserializer extends JsonDeserializer<BigDecimal> {

        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)
                    && !parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
                return (BigDecimal) context.handleUnexpectedToken(
                        BigDecimal.class, parser);
            }
            return parser.getDecimalValue();
        }
    }

    @io.quarkus.runtime.annotations.RegisterForReflection
    public record TargetView(Long employeeId, String month, BigDecimal weeklyHours) {
    }
}
