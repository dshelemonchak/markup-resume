package io.github.dshelemonchak.markupresume.resume.content;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = Summary.class, name = "summary"),
    @JsonSubTypes.Type(value = Skills.class, name = "skills"),
    @JsonSubTypes.Type(value = Education.class, name = "education"),
    @JsonSubTypes.Type(value = Experience.class, name = "experience"),
    @JsonSubTypes.Type(value = Projects.class, name = "projects"),
    @JsonSubTypes.Type(value = Languages.class, name = "languages")
})
public sealed interface Section permits Summary, Skills, Education, Experience, Projects, Languages {}
