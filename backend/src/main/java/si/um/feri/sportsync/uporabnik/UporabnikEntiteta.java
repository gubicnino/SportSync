package si.um.feri.sportsync.uporabnik;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/** Uporabnik z narocninami; {@code zeton} je skrivni del naslova njegovega koledarja ICS. */
@Entity
@Table(name = "uporabniki")
@Getter
@Setter
public class UporabnikEntiteta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private String ime;
	private String zeton = UUID.randomUUID().toString().replace("-", "");
	/** Vsi izbrani sporti. */
	@ElementCollection(fetch = FetchType.EAGER)
	@Enumerated(EnumType.STRING)
	private Set<Sport> sporti = new LinkedHashSet<>();
	/** Izbrani sporti brez izbrane ekipe (vedno F1): uporabnik spremlja vse njihove dogodke. */
	@ElementCollection(fetch = FetchType.EAGER)
	@Enumerated(EnumType.STRING)
	private Set<Sport> celiSporti = new LinkedHashSet<>();
	@ElementCollection(fetch = FetchType.EAGER)
	private Set<String> ekipe = new LinkedHashSet<>();

	public boolean spremlja(PovezanDogodek d) {
		return DogodkiService.jeRocni(d.id()) || celiSporti.contains(d.sport()) || ekipe.stream().anyMatch(d::nastopaEkipa);
	}
}
