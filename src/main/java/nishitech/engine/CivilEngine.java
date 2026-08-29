package nishitech.engine;

import nishitech.model.CivilBOQ;

public class CivilEngine {
    public static CivilBOQ calculate(double lengthFeet, double breadthFeet, int floors) {
        double carpetArea = lengthFeet * breadthFeet;
        double builtUpArea = carpetArea * 1.15 * floors; // 15% allowance for walls & columns

        // Standard CPWD/IS Thumb-rule metrics
        double cementBags = builtUpArea * 0.4;         // 0.4 bags per sq.ft
        double steelKg = builtUpArea * 3.8;            // 3.8 kg per sq.ft
        double sandCft = builtUpArea * 1.8;            // 1.8 cft per sq.ft
        double aggregateCft = builtUpArea * 1.35;      // 1.35 cft per sq.ft
        double estimatedCostINR = builtUpArea * 1850;  // Standard basic rate: ₹1850/sq.ft

        return new CivilBOQ(
                carpetArea, builtUpArea, cementBags,
                steelKg, sandCft, aggregateCft, estimatedCostINR
        );
    }
}