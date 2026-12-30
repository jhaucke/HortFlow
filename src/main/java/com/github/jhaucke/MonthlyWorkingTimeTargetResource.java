package com.github.jhaucke;

import io.quarkus.panache.common.Sort;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;

@Path("/api/monthly-working-time-targets")
@Produces(MediaType.APPLICATION_JSON)
public class MonthlyWorkingTimeTargetResource {

    @Inject
    Clock clock;

    @GET
    public MonthView list(@QueryParam("month") String month) {
        YearMonth currentMonth = YearMonth.now(clock);
        YearMonth selectedMonth = month == null ? currentMonth : parseMonth(month);
        List<Employee> employees = Employee.listAll(
                Sort.ascending("lastName").and("firstName").and("id"));
        List<MonthlyWorkingTimeTarget> targets = MonthlyWorkingTimeTarget.list(
                "targetMonth", selectedMonth.toString());

        List<EmployeeTargetView> employeeViews = employees.stream()
                .map(employee -> new EmployeeTargetView(
                        employee.id,
                        employee.firstName,
                        employee.lastName,
                        targets.stream()
                                .filter(target -> target.employee.id.equals(employee.id))
                                .map(target -> target.weeklyHours)
                                .findFirst()
                                .orElse(null)))
                .toList();
        return new MonthView(
                selectedMonth.toString(),
                !selectedMonth.isBefore(currentMonth),
                employeeViews);
    }

    static YearMonth parseMonth(String month) {
        if (month == null || !month.matches("[0-9]{4}-[0-9]{2}")) {
            throw new jakarta.ws.rs.BadRequestException();
        }
        try {
            YearMonth parsed = YearMonth.parse(month);
            if (parsed.getYear() == 0) {
                throw new jakarta.ws.rs.BadRequestException();
            }
            return parsed;
        } catch (java.time.format.DateTimeParseException exception) {
            throw new jakarta.ws.rs.BadRequestException(exception);
        }
    }

    public record MonthView(String month, boolean editable, List<EmployeeTargetView> employees) {
    }

    public record EmployeeTargetView(
            Long id, String firstName, String lastName, BigDecimal weeklyHours) {
    }
}
