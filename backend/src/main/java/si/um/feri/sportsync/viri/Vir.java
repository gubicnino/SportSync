package si.um.feri.sportsync.viri;

/** Zunanji viri, ki se osvezujejo samodejno. Vsak uporablja drugo tehnologijo ali obliko. */
public enum Vir {
	ESPN("Tekme: štiri nogometne lige in NBA", "REST / JSON", "https://site.api.espn.com"),
	JOLPICA("Koledar in zmagovalci Formule 1", "REST / JSON", "https://api.jolpi.ca/ergast/f1"),
	FORMULA1("Vozniki, moštva in proge F1", "Web scraping / HTML", "https://www.formula1.com"),
	FORMULA23("Lestvice Formule 2 in 3", "Web scraping / HTML", "https://www.fiaformula2.com"),
	SURS("Športna aktivnost v Sloveniji", "PC-Axis", "https://pxweb.stat.si"),
	BBC("Športne novice", "RSS / XML", "https://feeds.bbci.co.uk/sport");

	private final String naziv;
	private final String tehnologija;
	private final String url;

	Vir(String naziv, String tehnologija, String url) {
		this.naziv = naziv;
		this.tehnologija = tehnologija;
		this.url = url;
	}

	public String naziv() {
		return naziv;
	}

	public String tehnologija() {
		return tehnologija;
	}

	public String url() {
		return url;
	}
}
