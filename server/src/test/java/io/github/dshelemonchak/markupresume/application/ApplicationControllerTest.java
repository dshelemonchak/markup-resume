package io.github.dshelemonchak.markupresume.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ApplicationControllerTest {

    @Test
    void writesStatusInCamelCaseAndDatesInIsoMillis() {
        ApplicationRow row = new ApplicationRow(
                UUID.randomUUID(),
                "Acme",
                "Dev",
                null,
                ApplicationStatus.NO_REPLY,
                null,
                null,
                false,
                true,
                Instant.parse("2026-11-02T10:00:00Z"),
                Instant.parse("2026-11-03T10:00:00Z"),
                null,
                null,
                null,
                null,
                null);

        String json =
                JsonMapper.builder().build().writeValueAsString(ApplicationController.ApplicationResponse.of(row));

        assertThat(json)
                .contains("\"status\":\"noReply\"", "\"appliedAt\":\"2026-11-02T10:00:00.000Z\"")
                .contains("\"sentRevision\":null", "\"resumeDeleted\":false");
    }
}
