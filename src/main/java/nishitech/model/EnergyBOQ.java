package nishitech.model;

public record EnergyBOQ(
        double totalRoofAreaSqFt,
        double usableSolarAreaSqFt,
        double solarCapacityKWp,
        double annualGenerationKWh,
        double estimatedSolarCostINR
) {}