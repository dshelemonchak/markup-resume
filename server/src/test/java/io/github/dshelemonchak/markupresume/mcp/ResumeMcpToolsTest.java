package io.github.dshelemonchak.markupresume.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.resume.ResumeLimitReached;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.Tag;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.UserService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ResumeMcpToolsTest {

    private final ResumeService resumeService = mock(ResumeService.class);
    private final ResumeMcpTools tools =
            new ResumeMcpTools(resumeService, mock(TemplateLibrary.class), mock(UserService.class));

    @BeforeEach
    void signInAlex() {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        new CurrentUser(UUID.randomUUID(), "Alex"), null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void setResumeTagsDescriptionNamesEveryAllowedTag() {
        assertThat(ResumeMcpTools.SET_RESUME_TAGS_DESCRIPTION)
                .contains(Stream.of(Tag.values()).map(Tag::label).toList());
    }

    @Test
    void tellsClaudeToWriteToAnExistingCvWhenTheUserHasTheMostCvs() {
        given(resumeService.createDocument(any(), anyString(), anyString(), any()))
                .willReturn(new ResumeLimitReached.TooManyResumes(100));

        assertThat(failureText(tools.createResume("frontend-acme", "{}")))
                .isEqualTo("You already have 100 CVs, the maximum; nothing was created. Write to an existing CV with"
                        + " write_resume instead, or tell the user.");
    }

    @Test
    void tellsClaudeToStartANewCvWhenOneHasTheMostRevisions() {
        given(resumeService.saveDocument(any(), anyString(), anyString(), any()))
                .willReturn(new ResumeLimitReached.TooManyRevisions(100));

        assertThat(failureText(tools.writeResume("senior-angular", "{}")))
                .isEqualTo("CV \"senior-angular\" has reached 100 revisions; no more can be written to it. Nothing"
                        + " was saved. Create a new CV with create_resume to continue, or tell the user.");
    }

    @Test
    void tellsClaudeHowMuchOfTheStorageIsUsed() {
        given(resumeService.saveDocument(any(), anyString(), anyString(), any()))
                .willReturn(new ResumeLimitReached.StorageFull(50 * 1024 * 1024 - 100, 50 * 1024 * 1024));

        assertThat(failureText(tools.writeResume("senior-angular", "{}")))
                .isEqualTo("The user's CVs and their revisions take 51200 KiB of the 51200 KiB allowed, and this"
                        + " content does not fit. Nothing was saved. Tell the user.");
    }

    @Test
    void tellsClaudeHowLongToWaitWhenWritesAreLimitedOrTheServerIsBusy() {
        given(resumeService.createDocument(any(), anyString(), anyString(), any()))
                .willReturn(new ResumeLimitReached.RateLimited(Duration.ofSeconds(42)));
        given(resumeService.saveDocument(any(), anyString(), anyString(), any()))
                .willReturn(new ResumeLimitReached.Busy(Duration.ofSeconds(5)));

        assertThat(failureText(tools.createResume("frontend-acme", "{}")))
                .isEqualTo("Too many writes; nothing was saved. Wait 42 seconds and retry.");
        assertThat(failureText(tools.writeResume("senior-angular", "{}")))
                .isEqualTo("The server is busy validating other CVs; nothing was saved. Retry in 5 seconds.");
    }

    private static String failureText(CallToolResult result) {
        assertThat(result.isError()).isTrue();
        return ((TextContent) result.content().getFirst()).text();
    }
}
