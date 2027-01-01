package si.um.feri.sportsync.koledar;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/** Zapis dogodkov v obliki iCalendar (RFC 5545), ki jo berejo Google, Apple in Outlook koledar. */
final class Ics {

	private static final DateTimeFormatter CAS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
	private static final DateTimeFormatter DAN = DateTimeFormatter.BASIC_ISO_DATE;
	private static final int NAJVEC_BAJTOV = 75;

	private Ics() {
	}

	static String koledar(String ime, List<PovezanDogodek> dogodki, Instant zdaj) {
		StringBuilder s = new StringBuilder();
		vrstica(s, "BEGIN:VCALENDAR");
		vrstica(s, "VERSION:2.0");
		vrstica(s, "PRODID:-//SportSync//SL");
		vrstica(s, "X-WR-CALNAME:" + ubezi("SportSync – " + ime));
		for (PovezanDogodek d : dogodki) {
			vrstica(s, "BEGIN:VEVENT");
			vrstica(s, "UID:" + d.id().replace(':', '-') + "@sportsync");
			vrstica(s, "DTSTAMP:" + CAS.format(zdaj.atOffset(ZoneOffset.UTC)));
			if (d.ura() == null) {
				vrstica(s, "DTSTART;VALUE=DATE:" + DAN.format(d.datum()));
			} else {
				LocalDateTime zacetek = d.datum().atTime(d.ura());
				vrstica(s, "DTSTART:" + CAS.format(zacetek));
				vrstica(s, "DTEND:" + CAS.format(zacetek.plusHours(2)));
			}
			String rezultat = d.prikazRezultata();
			vrstica(s, "SUMMARY:" + ubezi(d.naslov() + (rezultat.equals("-") ? "" : " (" + rezultat + ")")));
			vrstica(s, "DESCRIPTION:" + ubezi(d.tekmovanje()));
			if (d.prizorisce() != null) {
				vrstica(s, "LOCATION:" + ubezi(d.prizorisce()));
			}
			if (d.status() == EventStatus.CANCELLED) {
				vrstica(s, "STATUS:CANCELLED");
			}
			vrstica(s, "END:VEVENT");
		}
		vrstica(s, "END:VCALENDAR");
		return s.toString();
	}

	private static String ubezi(String besedilo) {
		return besedilo == null ? "" : besedilo.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
				.replaceAll("\\R", "\\\\n");
	}

	/** Vrstice, daljse od 75 bajtov, se prelomijo; nadaljevanje se zacne s presledkom. */
	private static void vrstica(StringBuilder s, String vsebina) {
		int bajtov = 0;
		for (int i = 0; i < vsebina.length();) {
			String znak = Character.toString(vsebina.codePointAt(i));
			int n = znak.getBytes(StandardCharsets.UTF_8).length;
			if (bajtov + n > NAJVEC_BAJTOV) {
				s.append("\r\n ");
				bajtov = 1;
			}
			s.append(znak);
			bajtov += n;
			i += znak.length();
		}
		s.append("\r\n");
	}
}
