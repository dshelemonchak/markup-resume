package io.github.dshelemonchak.markupresume.resume.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.dshelemonchak.markupresume.resume.content.Contact;
import io.github.dshelemonchak.markupresume.resume.content.ContactKind;
import io.github.dshelemonchak.markupresume.resume.content.Degree;
import io.github.dshelemonchak.markupresume.resume.content.Education;
import io.github.dshelemonchak.markupresume.resume.content.Employer;
import io.github.dshelemonchak.markupresume.resume.content.Experience;
import io.github.dshelemonchak.markupresume.resume.content.Languages;
import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.Project;
import io.github.dshelemonchak.markupresume.resume.content.Projects;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.School;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.SkillGroup;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HtmlToJsonMigrationTest {

    private static final String SUMMARY_TEXT =
            "Frontend engineer with **8 years** of experience building logistics, retail and travel products. "
                    + "I design **component libraries** and the data flow around them, so that teams ship features "
                    + "without rewriting the same screens. I like problems without an obvious answer: "
                    + "I prototype the options, measure them and take the chosen one to production.";

    private static final Person PERSON = new Person(
            "Alex Morgan",
            "Senior Frontend Engineer · Lisbon, Portugal · Remote",
            List.of(
                    new Contact(ContactKind.EMAIL, "alex.morgan@example.com", "mailto:alex.morgan@example.com"),
                    new Contact(ContactKind.LINKEDIN, "linkedin.com/in/example", "https://www.linkedin.com/in/example"),
                    new Contact(ContactKind.GITHUB, "github.com/example", "https://github.com/example"),
                    new Contact(ContactKind.PHONE, "+351 000 000 000", "tel:+351000000000")));

    private static final Section SUMMARY = new Summary("Summary", List.of(SUMMARY_TEXT));

    private static final Section SKILLS = new Skills(
            "Skills",
            List.of(
                    new SkillGroup(
                            "Frontend",
                            List.of(
                                    "**Angular**",
                                    "**TypeScript**",
                                    "RxJS",
                                    "Signals",
                                    "HTML / CSS",
                                    "Web Components")),
                    new SkillGroup(
                            "Practices", List.of("**Design systems**", "Accessibility", "Web performance", "Testing")),
                    new SkillGroup("Backend", List.of("Node.js, PostgreSQL, REST"))));

    private static final Section EDUCATION = new Education(
            "Education",
            List.of(new School(
                    "Example University of Technology",
                    List.of(
                            new Degree("September 2014", "June 2016", "Master's degree, Computer Science"),
                            new Degree("September 2010", "June 2014", "Bachelor's degree, Software Engineering")))));

    private static final Section LANGUAGES = new Languages("Languages", List.of("English (Native)", "Portuguese (B2)"));

    private static final List<Employer> EXPERIENCE_EMPLOYERS = List.of(new Employer(
            "Northwind Logistics - remote",
            "March 2019",
            null,
            List.of(
                    new Project(
                            "May 2021",
                            null,
                            "Senior Frontend Engineer",
                            "Logistics · Fleet planning platform",
                            List.of(
                                    "**Built the design system:** 40 components used by four product teams.",
                                    "**Cut load time in half:** lazy routes, smaller bundles and font subsetting.",
                                    "**Led the Signals migration:** moved 300 components without a feature freeze."),
                            null),
                    new Project(
                            "March 2019",
                            "April 2021",
                            "Frontend Engineer",
                            "Retail · Store operations app",
                            List.of(
                                    "**Offline first:** stock counts keep working without a connection.",
                                    "**Accessible forms:** keyboard and screen reader support for every screen."),
                            null))));

    @Test
    void mapsTheClassicExample() throws Exception {
        ResumeContent expected = new ResumeContent(
                "Alex Morgan – Senior Frontend Engineer",
                "classic",
                PERSON,
                List.of(SUMMARY, SKILLS, EDUCATION, LANGUAGES, new Experience("Experience", EXPERIENCE_EMPLOYERS)));

        assertThat(HtmlToJsonMigration.map(readFixture("classic-example.html"))).isEqualTo(expected);
    }

    @Test
    void mapsTheDevClassicExample() throws Exception {
        List<Employer> openSource = List.of(new Employer(
                "Route Planner - github.com/example/route-planner",
                "February 2024",
                null,
                List.of(new Project(
                        "February 2024",
                        null,
                        "Creator & Maintainer",
                        "Delivery route optimiser · TypeScript, Node.js",
                        List.of("**Used by small fleets:** plans 200 stops in under a second."),
                        null))));

        ResumeContent expected = new ResumeContent(
                "Alex Morgan – Senior Frontend Engineer",
                "classic",
                PERSON,
                List.of(
                        SUMMARY,
                        SKILLS,
                        EDUCATION,
                        LANGUAGES,
                        new Experience("Experience", EXPERIENCE_EMPLOYERS),
                        new Projects("Open Source", openSource)));

        assertThat(HtmlToJsonMigration.map(readFixture("dev-classic-example.html")))
                .isEqualTo(expected);
    }

    @Test
    void throwsOnUnmappableMarkup() {
        String html = """
                <!doctype html>
                <html lang="en">
                  <head>
                    <meta charset="utf-8" />
                    <title>Broken</title>
                  </head>
                  <body>
                    <main class="resume-page">
                      <header class="resume-header">
                        <h1 class="resume-name">Alex Morgan</h1>
                      </header>
                      <section class="resume-summary">
                        <h2 class="resume-summary-header">Summary</h2>
                        <p>Text.</p>
                      </section>
                      <div class="resume-columns">
                        <aside class="resume-sidebar">
                          <section class="resume-contacts">
                            <ul class="resume-contact-list"></ul>
                          </section>
                          <section class="resume-mystery">
                            <h2>Mystery</h2>
                          </section>
                        </aside>
                        <div class="resume-main"></div>
                      </div>
                    </main>
                  </body>
                </html>
                """;

        assertThatThrownBy(() -> HtmlToJsonMigration.map(html)).isInstanceOf(HtmlToJsonMigrationException.class);
    }

    private static String readFixture(String name) throws IOException, URISyntaxException {
        Path path = Path.of(
                HtmlToJsonMigrationTest.class.getResource("/migration/" + name).toURI());
        return Files.readString(path);
    }
}
