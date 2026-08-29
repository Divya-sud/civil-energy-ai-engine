package nishitech.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import nishitech.model.CivilBOQ;
import nishitech.model.EnergyBOQ;
import nishitech.model.ProjectInput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class OllamaService {

    private final ChatLanguageModel model;
    private final ObjectMapper mapper;

    public OllamaService(@Value("${GROQ_API_KEY:}") String apiKey) {
        this.model = OpenAiChatModel.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .apiKey(apiKey)
                .modelName("llama-3.3-70b-versatile")
                .temperature(0.2)
                .timeout(Duration.ofSeconds(60))
                .build();
        this.mapper = new ObjectMapper();
    }

    public ProjectInput extractParametersFromDocxText(String rawDocxText) {
        String prompt = """
            Extract engineering project parameters from the text below. 
            Return ONLY a raw JSON object with NO markdown formatting, matching this exact format:
            {"lengthFeet": <number>, "breadthFeet": <number>, "floors": <number>, "notes": "<string>"}

            If dimensions are missing, use defaults: lengthFeet: 50.0, breadthFeet: 30.0, floors: 1.

            Text:
            %s
            """.formatted(rawDocxText);

        try {
            String jsonResponse = model.generate(prompt).replaceAll("```json", "").replaceAll("```", "").trim();
            JsonNode root = mapper.readTree(jsonResponse);
            double length = root.path("lengthFeet").asDouble(50.0);
            double breadth = root.path("breadthFeet").asDouble(30.0);
            int floors = root.path("floors").asInt(1);
            String notes = root.path("notes").asText("Standard Residential / Commercial Design");
            return new ProjectInput(length, breadth, floors, notes);
        } catch (Exception e) {
            return new ProjectInput(50.0, 30.0, 1, rawDocxText);
        }
    }

    public String generateTechnicalReport(ProjectInput input, CivilBOQ civil, EnergyBOQ energy) {
        String prompt = """
            You are a Senior Civil Engineer and Renewable Energy Auditor.
            Generate a detailed technical design and estimation report based on the following verified calculation metrics:

            [PROJECT PARAMETERS]
            - Dimensions: %.1f ft x %.1f ft (Total Footprint: %.2f sq.ft)
            - Floors: %d (Built-Up Area: %.2f sq.ft)
            - Project Notes: %s

            [CIVIL ESTIMATION METRICS]
            - Cement: %.0f bags (50kg OPC/PPC)
            - Steel Reinforcement: %.0f kg (Fe550D TMT)
            - Sand: %.0f cu.ft
            - Coarse Aggregates: %.0f cu.ft
            - Base Civil Construction Cost: ₹%.2f

            [ENERGY & SOLAR AUDIT METRICS]
            - Usable Rooftop Area: %.2f sq.ft
            - Recommended Solar PV Capacity: %.2f kWp
            - Estimated Annual Yield: %.0f kWh (Units)
            - Estimated Solar Installation Cost: ₹%.2f

            Output a 4-part structured engineering report:
            1. Architectural & Civil Layout Recommendations
            2. Material BOQ (Bill of Quantities) Breakdown & Quality Standards
            3. Solar Power Generation, Net-Metering, and Payback Feasibility
            4. Structural Safety (Seismic & Wind Load) and Sustainability Guidelines
            """.formatted(
                input.lengthFeet(), input.breadthFeet(), civil.carpetAreaSqFt(),
                input.floors(), civil.builtUpAreaSqFt(), input.projectNotes(),
                civil.cementBags(), civil.steelKg(), civil.sandCft(), civil.aggregateCft(), civil.estimatedCostINR(),
                energy.usableSolarAreaSqFt(), energy.solarCapacityKWp(), energy.annualGenerationKWh(), energy.estimatedSolarCostINR()
        );

        return model.generate(prompt);
    }
}