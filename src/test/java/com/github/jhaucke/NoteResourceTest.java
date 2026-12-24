package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class NoteResourceTest {

    @Test
    void shouldCreateNote() {
        given()
                .contentType(ContentType.JSON)
                .body("{\"text\":\"  First HortFlow test  \"}")
                .when().post("/api/notes")
                .then()
                .statusCode(201)
                .header("Location", containsString("/api/notes/"))
                .body("id", notNullValue())
                .body("text", equalTo("First HortFlow test"))
                .body("createdAt", notNullValue());
    }

    @Test
    void shouldPersistCreatedNoteAndListItFirst() {
        String olderText = "Older note " + System.nanoTime();
        String newerText = "Newer note " + System.nanoTime();

        int olderId = createNote(olderText);
        int newerId = createNote(newerText);

        List<Map<String, Object>> notes = given()
                .when().get("/api/notes")
                .then()
                .statusCode(200)
                .extract().jsonPath().getList("$");

        int newerIndex = indexOfNote(notes, newerId);
        int olderIndex = indexOfNote(notes, olderId);
        assertTrue(newerIndex >= 0, "The newer note must be included in the response");
        assertTrue(olderIndex >= 0, "The older note must be included in the response");
        assertTrue(newerIndex < olderIndex, "The newer note must appear before the older note");
        assertEquals(newerText, notes.get(newerIndex).get("text"));
        assertEquals(olderText, notes.get(olderIndex).get("text"));
    }

    @Test
    void shouldRejectBlankNote() {
        given()
                .contentType(ContentType.JSON)
                .body("{\"text\":\"   \"}")
                .when().post("/api/notes")
                .then()
                .statusCode(400);
    }

    @Test
    void shouldRejectTooLongNote() {
        given()
                .contentType(ContentType.JSON)
                .body("{\"text\":\"" + "x".repeat(1001) + "\"}")
                .when().post("/api/notes")
                .then()
                .statusCode(400);
    }

    private static int createNote(String text) {
        Response response = given()
                .contentType(ContentType.JSON)
                .body("{\"text\":\"" + text + "\"}")
                .when().post("/api/notes")
                .then()
                .statusCode(201)
                .extract().response();

        return response.jsonPath().getInt("id");
    }

    private static int indexOfNote(List<Map<String, Object>> notes, int id) {
        for (int index = 0; index < notes.size(); index++) {
            if (((Number) notes.get(index).get("id")).intValue() == id) {
                return index;
            }
        }
        return -1;
    }
}
