package si.um.feri.sportsync.sport;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;

/** Vrstica v tabeli dogodkov; ostali deli aplikacije uporabljajo zapis {@link Dogodek} iz naloge 1. */
@Entity
@Table(name = "dogodki")
@Getter
@NoArgsConstructor
public class DogodekEntiteta {

	@Id
	private String id;
	@Enumerated(EnumType.STRING)
	private Sport sport;
	@Enumerated(EnumType.STRING)
	private EventType tip;
	private String tekmovanje;
	private String naslov;
	private LocalDate datum;
	private LocalTime ura;
	private String prizorisce;
	@Enumerated(EnumType.STRING)
	private EventStatus status;
	private String domaciId;
	private String gostjeId;
	private Integer rezultatDomaci;
	private Integer rezultatGostje;
	private String zmagovalec;

	public DogodekEntiteta(Dogodek d) {
		id = d.id();
		sport = d.sport();
		tip = d.tip();
		tekmovanje = d.tekmovanje();
		naslov = d.naslov();
		datum = d.datum();
		ura = d.ura();
		prizorisce = d.prizorisce();
		status = d.status();
		domaciId = d.domaciId();
		gostjeId = d.gostjeId();
		rezultatDomaci = d.rezultatDomaci();
		rezultatGostje = d.rezultatGostje();
		zmagovalec = d.zmagovalec();
	}

	public Dogodek zapis() {
		return new Dogodek(id, sport, tip, tekmovanje, naslov, datum, ura, prizorisce, status, domaciId, gostjeId,
				rezultatDomaci, rezultatGostje, zmagovalec);
	}
}
