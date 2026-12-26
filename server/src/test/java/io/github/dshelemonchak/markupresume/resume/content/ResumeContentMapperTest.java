package io.github.dshelemonchak.markupresume.resume.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

class ResumeContentMapperTest {

    private static final ResumeContent EXAMPLE = new ResumeContent(
            "Jane Doe",
            "classic",
            new Person(
                    "Jane Doe",
                    "Backend engineer",
                    List.of(
                            new Contact(ContactKind.EMAIL, "jane@example.com", "mailto:jane@example.com"),
                            new Contact(ContactKind.LOCATION, "Berlin", null))),
            List.of(
                    new Summary("Summary", List.of("Builds **reliable** systems.")),
                    new Skills("Skills", List.of(new SkillGroup("Languages", List.of("Java", "TypeScript")))),
                    new Education(
                            "Education",
                            List.of(new School(
                                    "TU Berlin", List.of(new Degree("2015", "2019", "B.Sc. Computer Science"))))),
                    new Experience(
                            "Experience",
                            List.of(new Employer(
                                    "Acme",
                                    "2019",
                                    "2023",
                                    List.of(new Project(
                                            "2019",
                                            "2023",
                                            "Engineer",
                                            "Fintech",
                                            List.of("Shipped X"),
                                            "Java, Kafka"))))),
                    new Projects(
                            "Projects",
                            List.of(new Employer(
                                    "Side project",
                                    "2020",
                                    null,
                                    List.of(new Project("2020", null, "Author", null, List.of("Built a CLI"), null))))),
                    new Languages("Languages", List.of("English", "German"))));

    @Test
    void roundTripsAFullResumeContentThroughEverySectionType() {
        String json = ResumeContentMapper.JSON.writeValueAsString(EXAMPLE);
        ResumeContent parsed = ResumeContentMapper.JSON.readValue(json, ResumeContent.class);

        assertThat(parsed).isEqualTo(EXAMPLE);
    }

    @Test
    void parsesAProjectWithoutAStackToNull() {
        String json = """
                {"fromDate": "2019", "toDate": null, "role": "Engineer", "domain": null, "achievements": []}
                """;

        assertThat(ResumeContentMapper.JSON.readValue(json, Project.class).stack())
                .isNull();
    }

    @Test
    void rejectsAnUnknownSectionType() {
        String json = """
                {
                  "title": "Jane Doe",
                  "template": "classic",
                  "person": {"name": "Jane Doe", "headline": null, "contacts": []},
                  "sections": [{"type": "hobbies", "title": "Hobbies", "items": []}]
                }
                """;

        assertThatThrownBy(() -> ResumeContentMapper.JSON.readValue(json, ResumeContent.class))
                .isInstanceOf(InvalidTypeIdException.class);
    }

    @Test
    void rejectsAnUnknownJsonProperty() {
        String json = """
                {
                  "title": "Jane Doe",
                  "template": "classic",
                  "surname": "Doe",
                  "person": {"name": "Jane Doe", "headline": null, "contacts": []},
                  "sections": []
                }
                """;

        assertThatThrownBy(() -> ResumeContentMapper.JSON.readValue(json, ResumeContent.class))
                .isInstanceOf(UnrecognizedPropertyException.class);
    }

    @Test
    void rejectsTrailingTokensAfterTheJsonDocument() {
        String json = """
                {
                  "title": "Jane Doe",
                  "template": "classic",
                  "person": {"name": "Jane Doe", "headline": null, "contacts": []},
                  "sections": []
                }
                {}
                """;

        assertThatThrownBy(() -> ResumeContentMapper.JSON.readValue(json, ResumeContent.class))
                .isInstanceOf(MismatchedInputException.class);
    }
}
