package com.github.jhaucke;

import io.quarkus.panache.common.Sort;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.time.Instant;
import java.util.List;

@Path("/api/notes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class NoteResource {

    @GET
    public List<Note> list() {
        return Note.listAll(Sort.descending("createdAt").and("id", Sort.Direction.Descending));
    }

    @POST
    @Transactional
    public Response create(@Valid CreateNoteRequest request) {
        Note note = new Note();
        note.text = request.text().trim();
        note.createdAt = Instant.now();
        note.persist();

        return Response.created(URI.create("/api/notes/" + note.id))
                .entity(note)
                .build();
    }

    public record CreateNoteRequest(
            @NotBlank @Size(max = 1000) String text) {
    }
}
