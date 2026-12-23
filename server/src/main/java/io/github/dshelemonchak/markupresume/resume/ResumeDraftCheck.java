package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import java.util.List;

public sealed interface ResumeDraftCheck {

    record Renderable(ResumeContent content) implements ResumeDraftCheck {}

    record Invalid(List<ResumeProblem> problems) implements ResumeDraftCheck {}
}
