package com.collector.chat.dto;

import com.collector.chat.domain.PiiType;

import java.util.List;

public record SendMessageResponse(
        boolean accepted,
        String warning,
        List<PiiType> detectedTypes,
        MessageResponse message
) {
    public static SendMessageResponse accepted(MessageResponse message) {
        return new SendMessageResponse(true, null, List.of(), message);
    }

    public static SendMessageResponse blocked(List<PiiType> detectedTypes) {
        return new SendMessageResponse(false,
                "Votre message n'a pas été envoyé : les adresses e-mail et numéros de téléphone ne sont pas autorisés. Continuez vos échanges sur Collector.shop.",
                detectedTypes,
                null);
    }
}
