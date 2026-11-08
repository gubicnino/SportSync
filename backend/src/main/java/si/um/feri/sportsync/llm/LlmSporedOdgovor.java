package si.um.feri.sportsync.llm;

import java.util.List;

/**
 * Razred, v katerega se deserializira JSON, ki ga vrne LLM. Oblika je dolocena s {@link #SHEMA}, ki
 * se poslje modelu (v {@code response_format} in v sistemskem promptu).
 */
public record LlmSporedOdgovor(String povzetek, List<LlmKomentarDogodka> dogodki) {

	/** JSON Schema odgovora; {@code id} se ujema z oznako dogodka v promptu ({@code E1}, {@code E2} ...). */
	public static final String SHEMA = """
			{
			  "type": "object",
			  "additionalProperties": false,
			  "required": ["povzetek", "dogodki"],
			  "properties": {
			    "povzetek": { "type": "string", "description": "2-3 stavki o obdobju z vidika ekipe" },
			    "dogodki": {
			      "type": "array",
			      "items": {
			        "type": "object",
			        "additionalProperties": false,
			        "required": ["id", "pomembnost", "komentar", "nasvet"],
			        "properties": {
			          "id": { "type": "string", "description": "oznaka dogodka iz prompta, npr. E1" },
			          "pomembnost": { "type": "integer", "minimum": 1, "maximum": 5 },
			          "komentar": { "type": "string", "description": "povzetek (koncano) ali predogled (prihaja)" },
			          "nasvet": { "type": "string", "description": "en stavek nasveta za ogled" }
			        }
			      }
			    }
			  }
			}
			""";
}
