package com.example.returnpath.rag.dto;

import java.util.List;

public record RagAskResponse(
        String question,
        String answer,
        boolean answeredFromContext,
        String generationModel,
        List<SourceCitationDto> sources
) {
}
