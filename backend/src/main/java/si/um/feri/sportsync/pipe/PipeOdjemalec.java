package si.um.feri.sportsync.pipe;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Odjemalec poimenovane cevi. Vsak zahtevek odpre svojo povezavo, poslje eno sporocilo in prebere
 * en odgovor; tako ponovni zagon streznika ne pusti "mrtve" povezave.
 *
 * <p>Okvir sporocila: 4-bajtna dolzina (big-endian) + JSON v UTF-8. Ce streznik ni dosegljiv,
 * odjemalec poskusi znova z narascajocim zamikom; ce ne odgovori pravocasno, se povezava zapre in
 * vrze {@link CevException.CasovnaOmejitev}. Klicoca nit nikoli ne obvisi.
 */
public class PipeOdjemalec implements AutoCloseable {

	static final int NAJVECJA_DOLZINA = 4 * 1024 * 1024;

	/** Rezultat enega klica, z meritvami za prikaz na strani. */
	public record Odgovor(String tip, JsonNode podatki, double trajanjeStreznikaMs, long trajanjeSkupajMs,
			int poskusov, int poslanihB, int prejetihB) {
	}

	private final Povezava.Odpiralec odpiralec;
	private final Duration rok;
	private final int poskusov;
	private final Duration zacetniZamik;
	private final JsonMapper json = JsonMapper.builder().build();
	private final ExecutorService izvajalec = Executors.newCachedThreadPool(r -> {
		Thread nit = new Thread(r, "pipe-odjemalec");
		nit.setDaemon(true);
		return nit;
	});

	public PipeOdjemalec(Povezava.Odpiralec odpiralec, Duration rok, int poskusov, Duration zacetniZamik) {
		this.odpiralec = odpiralec;
		this.rok = rok;
		this.poskusov = Math.max(1, poskusov);
		this.zacetniZamik = zacetniZamik;
	}

	public JsonMapper json() {
		return json;
	}

	/** Poslje zahtevek s ponovnimi poskusi povezovanja. */
	public Odgovor poslji(String tip, Object podatki) {
		return poslji(tip, podatki, poskusov);
	}

	/**
	 * @param najvecPoskusov koliko krat poskusiti vzpostaviti povezavo (1 = brez ponovnih poskusov,
	 *                       npr. za preverjanje stanja)
	 */
	public Odgovor poslji(String tip, Object podatki, int najvecPoskusov) {
		long zacetek = System.nanoTime();
		ObjectNode zahtevek = json.createObjectNode();
		zahtevek.put("id", UUID.randomUUID().toString());
		zahtevek.put("tip", tip);
		zahtevek.set("podatki", json.valueToTree(podatki));
		byte[] vsebina = json.writeValueAsBytes(zahtevek);

		int poskus = 0;
		Povezava povezava = null;
		IOException zadnja = null;
		long zamikMs = zacetniZamik.toMillis();
		while (povezava == null && poskus < najvecPoskusov) {
			poskus++;
			try {
				povezava = odpiralec.odpri();
			} catch (IOException e) {
				zadnja = e;
				if (poskus < najvecPoskusov) {
					spi(zamikMs);
					zamikMs *= 2;
				}
			}
		}
		if (povezava == null) {
			throw new CevException.Nedosegljiva("Streznik na cevi ni dosegljiv po " + poskus + " poskusih ("
					+ (zadnja == null ? "neznan razlog" : zadnja.getMessage()) + ").", zadnja);
		}

		byte[] odgovor = izmenjaj(povezava, vsebina);
		JsonNode koren;
		try {
			koren = json.readTree(odgovor);
		} catch (JacksonException e) {
			throw new CevException.NapakaStreznika("PROTOKOL", "Odgovor streznika ni veljaven JSON.");
		}
		String tipOdgovora = koren.path("tip").asString("");
		if (tipOdgovora.equals("NAPAKA")) {
			throw new CevException.NapakaStreznika(koren.path("koda").asString("NAPAKA"),
					koren.path("sporocilo").asString("Streznik je vrnil napako."));
		}
		if (!koren.path("id").asString("").equals(zahtevek.get("id").asString())) {
			throw new CevException.NapakaStreznika("PROTOKOL", "Odgovor ne pripada poslanemu zahtevku (drug id).");
		}
		long skupajMs = (System.nanoTime() - zacetek) / 1_000_000;
		return new Odgovor(tipOdgovora, koren.path("podatki"), koren.path("trajanjeMs").asDouble(0),
				skupajMs, poskus, vsebina.length + 4, odgovor.length + 4);
	}

	/** Zapis in branje teceta v loceni niti, da lahko uveljavimo rok tudi za blokirajoce branje iz cevi. */
	private byte[] izmenjaj(Povezava povezava, byte[] vsebina) {
		Future<byte[]> opravilo = izvajalec.submit(() -> {
			var izhod = new DataOutputStream(povezava.izhod());
			izhod.writeInt(vsebina.length);
			izhod.write(vsebina);
			izhod.flush();
			var vhod = new DataInputStream(povezava.vhod());
			int dolzina = vhod.readInt();
			if (dolzina <= 0 || dolzina > NAJVECJA_DOLZINA) {
				throw new IOException("Neveljavna dolzina odgovora: " + dolzina + " B");
			}
			byte[] odgovor = new byte[dolzina];
			vhod.readFully(odgovor);
			return odgovor;
		});
		boolean casovnaOmejitev = false;
		try {
			return opravilo.get(rok.toMillis(), TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			casovnaOmejitev = true;
			opravilo.cancel(true);
			throw new CevException.CasovnaOmejitev("Streznik ni odgovoril v " + rok.toMillis() + " ms.");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			casovnaOmejitev = true;
			throw new CevException.CasovnaOmejitev("Cakanje na odgovor je bilo prekinjeno.");
		} catch (ExecutionException e) {
			Throwable vzrok = e.getCause();
			if (vzrok instanceof EOFException) {
				throw new CevException.Nedosegljiva("Streznik je zaprl povezavo pred odgovorom.", vzrok);
			}
			if (vzrok instanceof IOException) {
				throw new CevException.Nedosegljiva("Povezava s cevjo se je prekinila: " + vzrok.getMessage(), vzrok);
			}
			throw new CevException.NapakaStreznika("NAPAKA", String.valueOf(vzrok));
		} finally {
			if (casovnaOmejitev) {
				// nit morda se visi v blokirajocem branju; zapiranje rocaja jo sprosti, izvedemo pa ga v
				// ozadju, ker se v Windows zapiranje sinhrone cevi med branjem lahko tudi samo zatakne
				izvajalec.execute(() -> zapri(povezava));
			} else {
				zapri(povezava);
			}
		}
	}

	private static void zapri(Povezava povezava) {
		if (povezava == null) {
			return;
		}
		try {
			povezava.close();
		} catch (IOException e) {
			// ze zaprta
		}
	}

	private static void spi(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	@Override
	public void close() {
		izvajalec.shutdownNow();
	}
}
