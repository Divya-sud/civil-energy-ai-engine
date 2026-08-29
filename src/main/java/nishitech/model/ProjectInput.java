package nishitech.model;

public record ProjectInput(
        double lengthFeet,
        double breadthFeet,
        int floors,
        String projectNotes
) {}