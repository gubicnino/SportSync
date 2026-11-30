package si.um.feri.sportsync.pipe;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Streznik v pomnilniku za teste: govori enak protokol kot C# streznik (dolzina + JSON), cev pa
 * nadomescata dva para {@link PipedInputStream}/{@link PipedOutputStream}.
 */
class LazniStreznik implements Povezava.Odpiralec {

	static final JsonMapper JSON = JsonMapper.builder().build();

	/** Iz zahtevka naredi odgovor; {@code null} = streznik ne odgovori (za test casovne omejitve). */
	private final UnaryOperator<JsonNode> obdelava;
	final List<JsonNode> prejeti = new CopyOnWriteArrayList<>();
	final List<Integer> prejeteDolzine = new CopyOnWriteArrayList<>();
	final AtomicInteger poskusovPovezave = new AtomicInteger();
	/** Koliko prvih poskusov povezave zavrne, kot da streznik se ne tece. */
	volatile int zavrniPrvih;
	volatile boolean ugasnjen;

	LazniStreznik(UnaryOperator<JsonNode> obdelava) {
		this.obdelava = obdelava;
	}

	static ObjectNode odgovor(JsonNode zahtevek, String tip, JsonNode podatki) {
		ObjectNode o = JSON.createObjectNode();
		o.put("id", zahtevek.path("id").asString());
		o.put("tip", tip);
		o.set("podatki", podatki);
		o.put("trajanjeMs", 0.42);
		return o;
	}

	@Override
	public Povezava odpri() throws IOException {
		int poskus = poskusovPovezave.incrementAndGet();
		if (ugasnjen || poskus <= zavrniPrvih) {
			throw new IOException("The system cannot find the file specified");
		}
		var odjemalecPise = new PipedOutputStream();
		var strezikBere = new PipedInputStream(odjemalecPise, 1 << 20);
		var streznikPise = new PipedOutputStream();
		var odjemalecBere = new PipedInputStream(streznikPise, 1 << 20);

		Thread nit = new Thread(() -> {
			try (var vhod = new DataInputStream(strezikBere); var izhod = new DataOutputStream(streznikPise)) {
				int dolzina = vhod.readInt();
				prejeteDolzine.add(dolzina);
				byte[] vsebina = vhod.readNBytes(dolzina);
				JsonNode zahtevek = JSON.readTree(vsebina);
				prejeti.add(zahtevek);
				JsonNode odgovor = obdelava.apply(zahtevek);
				if (odgovor == null) {
					Thread.sleep(10_000);
					return;
				}
				byte[] b = JSON.writeValueAsBytes(odgovor);
				izhod.writeInt(b.length);
				izhod.write(b);
				izhod.flush();
			} catch (IOException | InterruptedException e) {
				// odjemalec je odsel
			}
		}, "lazni-streznik");
		nit.setDaemon(true);
		nit.start();

		return new Povezava() {
			public InputStream vhod() { return odjemalecBere; }
			public OutputStream izhod() { return odjemalecPise; }
			public void close() throws IOException {
				odjemalecPise.close();
				odjemalecBere.close();
			}
		};
	}
}
