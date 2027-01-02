package com.github.jhaucke;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;

@Path("/api/employee-events")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class EmployeeEventResource {

    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter ISO_TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    @GET
    public List<EmployeeEventView> list(
            @QueryParam("from") String from, @QueryParam("to") String to) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        if (toDate.isBefore(fromDate)) {
            throw new BadRequestException();
        }
        return EmployeeEvent.<EmployeeEvent>list(
                        "startDate <= ?1 and endDate >= ?2", toDate, fromDate)
                .stream()
                .map(EmployeeEventView::new)
                .toList();
    }

    @POST
    @Transactional
    public Response create(@Valid @NotNull EmployeeEventRequest request) {
        EmployeeEvent event = new EmployeeEvent();
        apply(request, event);
        event.persist();
        return Response.created(URI.create("/api/employee-events/" + event.id))
                .entity(new EmployeeEventView(event))
                .build();
    }

    @GET
    @Path("/{id}")
    public EmployeeEventView read(@PathParam("id") long id) {
        return new EmployeeEventView(findEvent(id));
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public EmployeeEventView update(
            @PathParam("id") long id, @Valid @NotNull EmployeeEventRequest request) {
        EmployeeEvent event = findEvent(id);
        apply(request, event);
        return new EmployeeEventView(event);
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public Response delete(@PathParam("id") long id) {
        findEvent(id).delete();
        return Response.noContent().build();
    }

    private static EmployeeEvent findEvent(long id) {
        EmployeeEvent event = EmployeeEvent.findById(id);
        if (event == null) {
            throw new NotFoundException();
        }
        return event;
    }

    private static LocalDate parseDate(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new BadRequestException();
        }
        try {
            LocalDate date = LocalDate.parse(value, ISO_DATE);
            if (date.getYear() == 0) {
                throw new BadRequestException();
            }
            return date;
        } catch (DateTimeParseException exception) {
            throw new BadRequestException(exception);
        }
    }

    private static void apply(EmployeeEventRequest request, EmployeeEvent event) {
        Employee employee = Employee.findById(request.employeeId());
        if (employee == null) {
            throw new NotFoundException();
        }
        event.employee = employee;
        event.type = request.type();
        event.startDate = request.startDate();
        event.endDate = request.endDate();
        event.allDay = request.allDay();
        event.startTime = request.allDay() ? null : request.startTime();
        event.endTime = request.allDay() ? null : request.endTime();
        event.note = request.note();
    }

    public record EmployeeEventRequest(
            @NotNull Long employeeId,
            @NotNull EmployeeEvent.Type type,
            @NotNull
            @JsonDeserialize(using = StrictLocalDateDeserializer.class)
            LocalDate startDate,
            @NotNull
            @JsonDeserialize(using = StrictLocalDateDeserializer.class)
            LocalDate endDate,
            @NotNull
            @JsonDeserialize(using = StrictBooleanDeserializer.class)
            Boolean allDay,
            @JsonDeserialize(using = StrictLocalTimeDeserializer.class)
            LocalTime startTime,
            @JsonDeserialize(using = StrictLocalTimeDeserializer.class)
            LocalTime endTime,
            @Size(max = 1000)
            @JsonDeserialize(using = StrictStringDeserializer.class)
            String note) {

        public EmployeeEventRequest {
            note = note == null || note.isBlank() ? null : note.trim();
        }

        @AssertTrue
        public boolean isDateRangeValid() {
            return startDate == null || endDate == null || !endDate.isBefore(startDate);
        }

        @AssertTrue
        public boolean isTimeRangeValid() {
            if (allDay == null || Boolean.TRUE.equals(allDay)) {
                return true;
            }
            if (startTime == null || endTime == null) {
                return false;
            }
            return startDate == null || endDate == null
                    || !startDate.equals(endDate)
                    || endTime.isAfter(startTime);
        }
    }

    public static class StrictBooleanDeserializer extends JsonDeserializer<Boolean> {

        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (parser.hasToken(JsonToken.VALUE_TRUE)) {
                return true;
            }
            if (parser.hasToken(JsonToken.VALUE_FALSE)) {
                return false;
            }
            return (Boolean) context.handleUnexpectedToken(Boolean.class, parser);
        }
    }

    public static class StrictStringDeserializer extends JsonDeserializer<String> {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (String) context.handleUnexpectedToken(String.class, parser);
            }
            return parser.getText();
        }
    }

    public static class StrictLocalDateDeserializer extends JsonDeserializer<LocalDate> {

        @Override
        public LocalDate deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (LocalDate) context.handleUnexpectedToken(LocalDate.class, parser);
            }
            String value = parser.getText();
            if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                return (LocalDate) context.handleWeirdStringValue(
                        LocalDate.class, value, "Expected an ISO date in YYYY-MM-DD format");
            }
            try {
                LocalDate date = LocalDate.parse(value, ISO_DATE);
                if (date.getYear() == 0) {
                    throw new DateTimeParseException("Year zero is not supported", value, 0);
                }
                return date;
            } catch (DateTimeParseException exception) {
                return (LocalDate) context.handleWeirdStringValue(
                        LocalDate.class, value, "Invalid ISO calendar date");
            }
        }
    }

    public static class StrictLocalTimeDeserializer extends JsonDeserializer<LocalTime> {

        @Override
        public LocalTime deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (LocalTime) context.handleUnexpectedToken(LocalTime.class, parser);
            }
            String value = parser.getText();
            if (!value.matches("[0-9]{2}:[0-9]{2}")) {
                return (LocalTime) context.handleWeirdStringValue(
                        LocalTime.class, value, "Expected a time in HH:mm format");
            }
            try {
                return LocalTime.parse(value, ISO_TIME);
            } catch (DateTimeParseException exception) {
                return (LocalTime) context.handleWeirdStringValue(
                        LocalTime.class, value, "Invalid HH:mm time");
            }
        }
    }

    public record EmployeeEventView(
            Long id,
            Long employeeId,
            EmployeeEvent.Type type,
            LocalDate startDate,
            LocalDate endDate,
            boolean allDay,
            String startTime,
            String endTime,
            String note) {

        public EmployeeEventView(EmployeeEvent event) {
            this(event.id, event.employee.id, event.type, event.startDate, event.endDate,
                    event.allDay, formatTime(event.startTime), formatTime(event.endTime), event.note);
        }

        private static String formatTime(LocalTime time) {
            return time == null ? null : time.format(ISO_TIME);
        }
    }
}
