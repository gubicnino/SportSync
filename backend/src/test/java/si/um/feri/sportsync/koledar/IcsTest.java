package si.um.feri.sportsync.koledar;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

class IcsTest {

	@Test
	void zapiseCasUbeziZnakeInPrelomiDolgeVrstice() {
		var d = new PovezanDogodek("rocno:1", Sport.FOOTBALL, EventType.MATCH, "Liga", "Derbi, drugi del; " + "č".repeat(60),
				LocalDate.of(2027, 1, 2), LocalTime.of(23, 30), "Ljudski vrt", EventStatus.FINISHED, null, null, 2, 1, null);

		String ics = Ics.koledar("Ana", List.of(d), Instant.parse("2027-01-01T10:00:00Z"));

		assertThat(ics).contains("DTSTART:20270102T233000Z\r\n", "DTEND:20270103T013000Z\r\n", "Derbi\\, drugi del\\; ");
		assertThat(ics.split("\r\n")).allMatch(v -> v.getBytes(StandardCharsets.UTF_8).length <= 75);
		assertThat(ics.replace("\r\n ", "")).contains("č".repeat(60) + " (2 : 1)");
	}
}
