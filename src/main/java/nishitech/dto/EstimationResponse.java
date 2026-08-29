package nishitech.dto;

import nishitech.model.CivilBOQ;
import nishitech.model.EnergyBOQ;
import nishitech.model.ProjectInput;
import java.util.Map;

public record EstimationResponse(
        ProjectInput input,
        CivilBOQ civilBOQ,
        EnergyBOQ energyBOQ,
        String aiReport,
        Map<String, String> render3dImageStyles
) {}