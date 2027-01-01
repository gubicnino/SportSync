package si.um.feri.sportsync.sport;

import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/** Sporocilo na event busu: z dogodkom se je nekaj zgodilo. Posiljatelj ne ve, kdo ga poslusa. */
public record DogodekSprememba(Vrsta vrsta, PovezanDogodek dogodek) {

	public enum Vrsta {
		DODAN, UREJEN, IZBRISAN, PRESTAVLJEN, KONCAN
	}
}
