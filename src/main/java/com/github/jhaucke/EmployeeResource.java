package com.github.jhaucke;

import io.quarkus.panache.common.Sort;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.util.List;

@Path("/api/employees")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class EmployeeResource {

    @GET
    public List<Employee> list() {
        return Employee.listAll(Sort.ascending("lastName").and("firstName").and("id"));
    }

    @POST
    @Transactional
    public Response create(@Valid @NotNull EmployeeNameRequest request) {
        Employee employee = new Employee();
        employee.firstName = request.firstName();
        employee.lastName = request.lastName();
        employee.persist();

        return Response.created(URI.create("/api/employees/" + employee.id))
                .entity(employee)
                .build();
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public Employee update(
            @PathParam("id") long id, @Valid @NotNull EmployeeNameRequest request) {
        Employee employee = Employee.findById(id);
        if (employee == null) {
            throw new NotFoundException();
        }
        employee.firstName = request.firstName();
        employee.lastName = request.lastName();
        return employee;
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public Response delete(@PathParam("id") long id) {
        Employee employee = Employee.findById(id);
        if (employee == null) {
            throw new NotFoundException();
        }
        if (MonthlyWorkingTimeTarget.count("employee", employee) > 0
                || EmployeeEvent.count("employee", employee) > 0) {
            return Response.status(Response.Status.CONFLICT).build();
        }
        employee.delete();
        return Response.noContent().build();
    }

    public record EmployeeNameRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName) {

        public EmployeeNameRequest {
            firstName = firstName == null ? null : firstName.trim();
            lastName = lastName == null ? null : lastName.trim();
        }
    }
}
