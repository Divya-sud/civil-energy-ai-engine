package nishitech.engine;

import nishitech.model.EnergyBOQ;

public class EnergyEngine {
    public static EnergyBOQ calculate(double lengthFeet, double breadthFeet) {
        double totalRoofArea = lengthFeet * breadthFeet;
        double usableSolarArea = totalRoofArea * 0.70; // 70% shadow-free area

        // Standard 100 sq.ft per 1 kWp panel benchmark
        double solarCapacityKWp = usableSolarArea / 100.0;
        double annualGenerationKWh = solarCapacityKWp * 4.5 * 320; // 4.5 kWh/kWp/day * 320 sunny days
        double estimatedSolarCostINR = solarCapacityKWp * 55000;   // ₹55,000 per kWp on-grid

        return new EnergyBOQ(
                totalRoofArea, usableSolarArea,
                solarCapacityKWp, annualGenerationKWh, estimatedSolarCostINR
        );
    }
}