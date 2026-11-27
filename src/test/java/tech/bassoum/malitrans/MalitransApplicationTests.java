package tech.bassoum.malitrans;

import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MalitransApplicationTests extends AbstractIntegrationTest {

	@Test
	void contextLoads() {
	}

	@Test
	void documentationOpenApiDisponible() throws Exception {
		get("/v3/api-docs", null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.openapi").exists())
				.andExpect(jsonPath("$.paths['/api/billets/acheter']").exists())
				.andExpect(jsonPath("$.components.securitySchemes.jwt.scheme").value("bearer"));
	}
}
