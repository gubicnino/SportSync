package si.um.feri.sportsync.sport;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import si.um.feri.sportsync.xmljson.model.Ekipa;
import si.um.feri.sportsync.xmljson.model.Sport;

/** Vrstica v tabeli ekip; ostali deli aplikacije uporabljajo zapis {@link Ekipa} iz naloge 1. */
@Entity
@Table(name = "ekipe")
@Getter
@NoArgsConstructor
public class EkipaEntiteta {

	@Id
	private String id;
	@Enumerated(EnumType.STRING)
	private Sport sport;
	private String ime;
	private String kratkoIme;
	private String tekmovanje;
	private String mesto;
	private Integer ustanovljena;
	private String grbUrl;

	public EkipaEntiteta(Ekipa e) {
		id = e.id();
		sport = e.sport();
		ime = e.ime();
		kratkoIme = e.kratkoIme();
		tekmovanje = e.tekmovanje();
		mesto = e.mesto();
		ustanovljena = e.ustanovljena();
		grbUrl = e.grbUrl();
	}

	public Ekipa zapis() {
		return new Ekipa(id, sport, ime, kratkoIme, tekmovanje, mesto, ustanovljena, grbUrl);
	}
}
