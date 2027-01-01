package si.um.feri.sportsync.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LlmConfigTest {

	@Test
	void dovoliSamoBrezplacneModele() {
		assertThat(LlmConfig.brezplacni(" a/b:free, c/d:free ")).containsExactly("a/b:free", "c/d:free");
		assertThatThrownBy(() -> LlmConfig.brezplacni("a/b:free,c/d")).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("c/d");
	}
}
