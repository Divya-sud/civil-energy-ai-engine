package nishitech.dto;

public record EstimationRequest(
        double lengthFeet,
        double breadthFeet,
        int floors,
        String projectNotes
) {}