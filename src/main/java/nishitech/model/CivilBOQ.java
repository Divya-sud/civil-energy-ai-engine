package nishitech.model;

public record CivilBOQ(
        double carpetAreaSqFt,
        double builtUpAreaSqFt,
        double cementBags,
        double steelKg,
        double sandCft,
        double aggregateCft,
        double estimatedCostINR
) {}