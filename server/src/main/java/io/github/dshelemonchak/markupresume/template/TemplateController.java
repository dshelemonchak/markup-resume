package io.github.dshelemonchak.markupresume.template;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TemplateController {

    private final TemplateLibrary templateLibrary;

    TemplateController(TemplateLibrary templateLibrary) {
        this.templateLibrary = templateLibrary;
    }

    @GetMapping("/api/v1/templates")
    List<TemplateResponse> templates() {
        return templateLibrary.names().stream()
                .map(name -> new TemplateResponse(
                        name, templateLibrary.sections(name).orElse(List.of())))
                .toList();
    }

    record TemplateResponse(String name, List<String> sections) {}
}
